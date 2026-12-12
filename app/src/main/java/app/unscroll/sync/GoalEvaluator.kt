package app.unscroll.sync

import app.unscroll.data.local.Settings
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.toRemoteError
import app.unscroll.engine.goals.GoalMetric
import app.unscroll.engine.goals.GoalMetricRegistry
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.quests.QuestRules
import app.unscroll.engine.time.Clock
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * What one [GoalEvaluator.run] did. [error] is the failure that ended the run (no connection, or not signed in): what
 * was already sent stays sent and the rest is tried again next time.
 */
data class SyncReport(
    val resultsSent: Int = 0,
    val gainsSent: Int = 0,
    /** Goals left out: their template is off, newer than this app, or their params could not be read. */
    val skippedGoals: Int = 0,
    /** Goals or groups the server refused for another reason. The run went on with the others. */
    val failedGoals: Int = 0,
    val error: RemoteError? = null
)

/**
 * The daily goal evaluation (#21). On the device it decides for each day whether each active group goal was met, and
 * sends only that boolean (and whether to show the person's name). On the first run of a new week it also sends the
 * week's rounded half-hour gain and asks for the weekly recap. Raw usage never leaves the phone (ADR 0004).
 *
 * A day is sent once: it is remembered in [SettingsStore] after the server accepted it. Runs overlap safely (one at a
 * time), so the worker and the demo action can't send a day twice.
 */
class GoalEvaluator(
    private val remote: GoalSyncRemote,
    private val usage: GoalUsageSource,
    private val settings: SettingsStore,
    private val metrics: GoalMetricRegistry,
    private val progress: ForgivingProgress,
    private val clock: Clock,
    /** Gets short messages that never hold a package name or a minute count. */
    private val log: (String) -> Unit = {}
) {
    private val mutex = Mutex()

    /**
     * Sends every finished day of every active goal that was not sent yet, then the weekly gain if the last week is not
     * done. With [includeToday] (the demo action) today is evaluated as well, although it is not over: it is not
     * remembered, so the real result still goes out after midnight. In demo mode nothing is remembered: the demo
     * clock is ahead of the real days, and the real results must still go out once demo mode is off.
     */
    suspend fun run(includeToday: Boolean = false): SyncReport = mutex.withLock {
        val state = settings.settings.first()
        val goals = remote.activeGoals().getOrElse { return@withLock SyncReport(error = it.toRemoteError()) }
        val daily = sendDailyResults(goals, state, includeToday)
        if (daily.error != null) return@withLock daily
        val weekly = sendWeeklyGains(state)
        daily.copy(
            gainsSent = weekly.gainsSent,
            failedGoals = daily.failedGoals + weekly.failedGoals,
            error = weekly.error
        )
    }

    private suspend fun sendDailyResults(goals: List<Goal>, state: Settings, includeToday: Boolean): SyncReport {
        val today = today()
        val lastDay = if (includeToday) today else today.minusDays(1)
        val sent = mutableSetOf<String>()
        var resultsSent = 0
        var skipped = 0
        var failed = 0
        var error: RemoteError? = null

        try {
            goals@ for (goal in goals) {
                val metric = metricFor(goal)
                if (metric == null) {
                    skipped++
                    continue
                }
                val days = pendingDays(goal, lastDay, state)
                if (days.isEmpty()) continue

                val recorded = usage.recordedDays(days.first().minusDays(HISTORY_DAYS), days.last())
                for (day in days) {
                    // A finished day with no data was not measured (the service may not have run): try it again later.
                    val dayUsage = recorded.firstOrNull { it.date == day } ?: emptyDay(day, today) ?: continue
                    val met = try {
                        metric.isMet(dayUsage, recorded.filter { it.date < day }, goal.params)
                    } catch (e: IllegalArgumentException) {
                        log("Goal metric ${goal.metricType} has params that can't be read")
                        skipped++
                        continue@goals
                    }
                    val failure = remote.submitDailyResult(goal.id, day, met, showName = state.hiddenNameDay != day)
                        .exceptionOrNull()
                    if (failure != null) {
                        val remoteError = failure.toRemoteError()
                        // Another reason (a refused day, a goal that changed) would repeat: leave this goal, go on.
                        if (remoteError.kind in STOPPING_KINDS) error = remoteError else failed++
                        if (error != null) break@goals else continue@goals
                    }
                    resultsSent++
                    if (day != today) sent += resultKey(goal.id, day)
                }
            }
        } finally {
            val activeIds = goals.map { it.id }.toSet()
            if (!state.demoMode) {
                remember {
                    settings.updateSubmittedResults { old ->
                        old.filter { it.substringBefore(KEY_SEPARATOR) in activeIds }.toSet() + sent
                    }
                }
            }
        }
        return SyncReport(resultsSent = resultsSent, skippedGoals = skipped, failedGoals = failed, error = error)
    }

    private suspend fun sendWeeklyGains(state: Settings): SyncReport {
        val groupIds = remote.groupIds().getOrElse { return SyncReport(error = it.toRemoteError()) }
        val weekStart = QuestRules(clock).weekStart().minusWeeks(1)
        val pending = groupIds.filter { gainKey(it, weekStart) !in state.submittedGains }
        val done = mutableSetOf<String>()
        var gainsSent = 0
        var failed = 0
        var error: RemoteError? = null

        try {
            if (pending.isNotEmpty()) {
                val days = usage.recordedDays(weekStart.minusWeeks(1), weekStart.plusDays(DAYS_PER_WEEK - 1))
                // Null when either week has too little data: nothing is sent, but the recap can still be asked for.
                val gain = progress.weeklyGain(days, state.targetPackages, weekStart)
                for (groupId in pending) {
                    // The recap is asked for only after the gain went in. The gain is an upsert, so sending it again on
                    // the next run is fine; the group is done once the recap exists.
                    val failure = gain?.let { remote.submitWeeklyGain(groupId, weekStart, it).exceptionOrNull() }
                    val recap = if (failure == null) remote.postWeeklyRecap(groupId, weekStart) else null
                    val problem = failure ?: recap?.exceptionOrNull()
                    if (problem != null) {
                        val remoteError = problem.toRemoteError()
                        if (remoteError.kind in STOPPING_KINDS) error = remoteError else failed++
                        if (error != null) break else continue
                    }
                    if (gain != null) gainsSent++
                    // False: the server isn't ready (the week isn't over in its UTC date, or too few members sent a
                    // gain). Ask again on the next run; any member's app can post it.
                    if (recap?.getOrNull() == true) done += gainKey(groupId, weekStart)
                }
            }
        } finally {
            if (!state.demoMode) {
                remember {
                    settings.updateSubmittedGains { old ->
                        old.filter { it.substringBefore(KEY_SEPARATOR) in groupIds }.toSet() + done
                    }
                }
            }
        }
        return SyncReport(gainsSent = gainsSent, failedGoals = failed, error = error)
    }

    /** Null when the goal can't be evaluated: its template is off or newer than this app. */
    private fun metricFor(goal: Goal): GoalMetric? {
        val type = goal.metricType ?: return null
        return try {
            metrics.get(type)
        } catch (e: IllegalArgumentException) {
            log("Goal metric $type is not known to this app")
            null
        }
    }

    /** The days of [goal]'s window up to [lastDay] that were not sent yet, oldest first. */
    private fun pendingDays(goal: Goal, lastDay: LocalDate, state: Settings): List<LocalDate> {
        val last = minOf(goal.lastDay, lastDay)
        return generateSequence(goal.startDate) { it.plusDays(1) }
            .takeWhile { it <= last }
            .filter { resultKey(goal.id, it) !in state.submittedResults }
            .toList()
    }

    /** Today may have no sessions yet, which is a real answer for the demo; any other day without data is skipped. */
    private fun emptyDay(day: LocalDate, today: LocalDate): DayUsage? =
        if (day == today) DayUsage(day, emptyMap(), emptyList()) else null

    /** Saving what was sent must finish even when the run is cancelled, or the same days would be sent again. */
    private suspend fun remember(write: suspend () -> Unit) {
        withContext(NonCancellable) {
            try {
                write()
            } catch (e: IOException) {
                log("Could not save which results were sent")
            }
        }
    }

    private fun today(): LocalDate = clock.now().atZone(clock.zone).toLocalDate()

    private companion object {
        const val KEY_SEPARATOR = '|'

        /** Failures that end a run: nothing else would get through either. */
        val STOPPING_KINDS = setOf(RemoteError.Kind.NETWORK, RemoteError.Kind.AUTH, RemoteError.Kind.OFFLINE)
        const val DAYS_PER_WEEK = 7L

        /** `improve_vs_last_week` reads the seven days before the day it judges. */
        const val HISTORY_DAYS = 7L

        fun resultKey(goalId: String, day: LocalDate) = "$goalId$KEY_SEPARATOR${day.toEpochDay()}"

        fun gainKey(groupId: String, weekStart: LocalDate) = "$groupId$KEY_SEPARATOR${weekStart.toEpochDay()}"
    }
}
