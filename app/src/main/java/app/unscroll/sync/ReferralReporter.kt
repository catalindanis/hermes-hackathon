package app.unscroll.sync

import app.unscroll.data.local.Settings
import app.unscroll.data.local.UsageHistory
import app.unscroll.data.local.recordedDays
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.time.Clock
import app.unscroll.mandarin.currentMandarin
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tells the server once that an invited person's mandarin is ripe, so the inviter earns a week (ADR 0007). It does not
 * look at the access gate: a friend who becomes ripe on their last free day is still counted. Only the fact is sent,
 * never good days or usage.
 */
class ReferralReporter(
    private val plus: PlusRepository,
    private val history: UsageHistory,
    private val settings: Flow<Settings>,
    private val clock: Clock,
    private val config: AppConfig,
    /** Returns once the demo clock is restored and no demo history is being written. */
    private val awaitDemo: suspend () -> Unit = {},
    private val log: (String) -> Unit = {}
) {
    private val mutex = Mutex()

    /**
     * Safe to call at any time and never throws. Returns why the report failed, so the next run can try again, or null
     * when nothing failed (sent, or nothing to send yet).
     */
    suspend fun report(): RemoteError? = mutex.withLock {
        try {
            awaitDemo()
            val current = settings.first()
            if (!current.inviteCodeUsed || current.qualificationReported || !isRipe(current)) return null
            // The repository saves `qualificationReported`, only after a call that succeeded.
            val error = plus.reportQualified().exceptionOrNull() as? RemoteError
            if (error != null) log("Referral report failed: ${error.kind}")
            error
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The type only: a message could name apps or hold ids.
            log("Referral report failed: ${e::class.java.simpleName}")
            null
        }
    }

    private suspend fun isRipe(current: Settings): Boolean {
        val installDate = current.installDate ?: return false
        val today = clock.now().atZone(clock.zone).toLocalDate()
        // Good days need the week before install too.
        val from = installDate.minusDays(DAYS_PER_WEEK)
        val days = recordedDays(
            from,
            today,
            history.sessions(startOf(from), startOf(today.plusDays(1))).first(),
            history.dailySummaries(from, today).first(),
            clock
        )
        return currentMandarin(current, today, days, config, ForgivingProgress(config.progress, clock)).ripe
    }

    private fun startOf(date: LocalDate) = date.atStartOfDay(clock.zone).toInstant()

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}
