package app.unscroll.sync

import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Goal
import app.unscroll.engine.model.DayUsage
import java.time.LocalDate
import kotlinx.coroutines.delay

data class Daily(val goalId: String, val day: LocalDate, val met: Boolean, val showName: Boolean)

data class Gain(val groupId: String, val weekStart: LocalDate, val halfHours: Int)

/** A server that records what it was sent, and fails on request. Failures are network errors. */
class FakeGoalSyncRemote : GoalSyncRemote {
    var goals: List<Goal> = emptyList()
    var goalsFailure: RemoteError? = null
    var groups: List<String> = emptyList()

    /** Fails the n-th call (counted from 1) to submit a daily result. */
    var failDailyCall: Int? = null
    var failGain = false
    var failRecap = false

    /** The answer of the recap call: false until the server is ready (week over, enough members). */
    var recapReady = true

    /** Refuses this goal's results as the server would a goal that changed (a `SERVER` error). */
    var refuseGoal: String? = null

    /** Makes every call take this long, so two runs can overlap. */
    var pauseMs = 0L

    val daily = mutableListOf<Daily>()
    val gains = mutableListOf<Gain>()
    val recaps = mutableListOf<Pair<String, LocalDate>>()

    /** Every argument of every write, as text. */
    val everything = mutableListOf<String>()

    private var dailyCalls = 0

    override suspend fun activeGoals(): Result<List<Goal>> =
        goalsFailure?.let { Result.failure(it) } ?: Result.success(goals)

    override suspend fun groupIds(): Result<List<String>> = Result.success(groups)

    override suspend fun submitDailyResult(
        goalId: String,
        day: LocalDate,
        met: Boolean,
        showName: Boolean
    ): Result<Unit> {
        if (pauseMs > 0) delay(pauseMs)
        dailyCalls++
        if (dailyCalls == failDailyCall) return Result.failure(RemoteError(RemoteError.Kind.NETWORK))
        if (goalId == refuseGoal) return Result.failure(RemoteError(RemoteError.Kind.SERVER))
        daily += Daily(goalId, day, met, showName)
        everything += "$goalId $day $met $showName"
        return Result.success(Unit)
    }

    override suspend fun submitWeeklyGain(groupId: String, weekStart: LocalDate, halfHours: Int): Result<Unit> {
        if (failGain) return Result.failure(RemoteError(RemoteError.Kind.NETWORK))
        gains += Gain(groupId, weekStart, halfHours)
        everything += "$groupId $weekStart $halfHours"
        return Result.success(Unit)
    }

    override suspend fun postWeeklyRecap(groupId: String, weekStart: LocalDate): Result<Boolean> {
        if (failRecap) return Result.failure(RemoteError(RemoteError.Kind.NETWORK))
        recaps += groupId to weekStart
        everything += "$groupId $weekStart"
        return Result.success(recapReady)
    }
}

/** Gives back only the days in the asked range, as the database does. */
class FakeGoalUsageSource : GoalUsageSource {
    var days: List<DayUsage> = emptyList()

    override suspend fun recordedDays(from: LocalDate, to: LocalDate): List<DayUsage> =
        days.filter { it.date >= from && it.date <= to }
}
