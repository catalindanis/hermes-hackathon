package app.unscroll.sync

import app.unscroll.data.remote.GoalRepository
import app.unscroll.data.remote.GroupRepository
import app.unscroll.data.remote.model.Goal
import java.time.LocalDate

/**
 * The server calls the daily goal evaluation needs. A small interface so the evaluation can be tested with a fake; the
 * real one is [RepositoryGoalSyncRemote]. Nothing here takes a package name or a minute count (ADR 0004).
 */
interface GoalSyncRemote {
    /** The goals with status `active` in the person's groups. A goal whose window has passed can still be in it. */
    suspend fun activeGoals(): Result<List<Goal>>

    suspend fun groupIds(): Result<List<String>>

    suspend fun submitDailyResult(goalId: String, day: LocalDate, met: Boolean, showName: Boolean): Result<Unit>

    suspend fun submitWeeklyGain(groupId: String, weekStart: LocalDate, halfHours: Int): Result<Unit>

    suspend fun postWeeklyRecap(groupId: String, weekStart: LocalDate): Result<Boolean>
}

class RepositoryGoalSyncRemote(private val goals: GoalRepository, private val groups: GroupRepository) :
    GoalSyncRemote {
    override suspend fun activeGoals(): Result<List<Goal>> = goals.activeGoals()

    override suspend fun groupIds(): Result<List<String>> = groups.myGroups().map { list -> list.map { it.id } }

    override suspend fun submitDailyResult(goalId: String, day: LocalDate, met: Boolean, showName: Boolean) =
        goals.submitDailyResult(goalId, day, met, showName)

    override suspend fun submitWeeklyGain(groupId: String, weekStart: LocalDate, halfHours: Int) =
        goals.submitWeeklyGain(groupId, weekStart, halfHours)

    override suspend fun postWeeklyRecap(groupId: String, weekStart: LocalDate) =
        goals.postWeeklyRecap(groupId, weekStart)
}
