package app.unscroll.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.unscroll.engine.config.GoalsConfig
import app.unscroll.engine.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Plans [GoalSyncWorker]: once a day just after local midnight, and once each time the app starts (to send days a
 * sleeping or offline phone missed). Both only run with a network connection.
 */
object GoalSyncScheduler {
    private const val DAILY_WORK = "goal-sync-daily"
    private const val START_WORK = "goal-sync-start"

    /** From [now] to the next local midnight plus [delayMinutes], so sensing has saved the finished day. */
    fun delayUntilNextRun(now: Instant, zone: ZoneId, delayMinutes: Int): Duration {
        val midnight = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        return Duration.between(now, midnight).plusMinutes(delayMinutes.toLong())
    }

    /**
     * Safe to call on every start. [wallClock] is the phone's real clock: WorkManager runs in real time even when the
     * demo clock is faster.
     */
    fun schedule(context: Context, wallClock: Clock, config: GoalsConfig) {
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val workManager = WorkManager.getInstance(context)

        val delay = delayUntilNextRun(wallClock.now(), wallClock.zone, config.evaluateDelayMinutes)
        val daily = PeriodicWorkRequestBuilder<GoalSyncWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        // KEEP: the first run stays anchored to the midnight it was planned for.
        workManager.enqueueUniquePeriodicWork(DAILY_WORK, ExistingPeriodicWorkPolicy.KEEP, daily)

        val onStart = OneTimeWorkRequestBuilder<GoalSyncWorker>().setConstraints(constraints).build()
        workManager.enqueueUniqueWork(START_WORK, ExistingWorkPolicy.KEEP, onStart)
    }
}
