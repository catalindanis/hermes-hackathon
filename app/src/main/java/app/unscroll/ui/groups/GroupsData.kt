package app.unscroll.ui.groups

import app.unscroll.data.remote.GoalRepository
import app.unscroll.data.remote.GroupRepository
import app.unscroll.data.remote.ProfileRepository
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.model.GoalTemplate
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.model.Member

/** What the group screens read and change. A failure carries a `RemoteError`. Tests use a fake. */
interface GroupsData {
    suspend fun displayName(): Result<String?>
    suspend fun setDisplayName(name: String): Result<Unit>
    suspend fun myGroups(): Result<List<Group>>
    suspend fun createGroup(name: String, emoji: String): Result<Group>
    suspend fun joinGroup(code: String): Result<String>
    suspend fun members(groupId: String): Result<List<Member>>
    suspend fun templates(): Result<List<GoalTemplate>>

    /** The running goals and the reached ones. */
    suspend fun goals(groupId: String): Result<List<Goal>>
    suspend fun goalProgress(groupId: String): Result<Map<String, Int>>

    /** Null [durationDays] or [requiredDays] takes the template's default. */
    suspend fun startGoal(
        groupId: String,
        templateId: String,
        durationDays: Int? = null,
        requiredDays: Int? = null
    ): Result<Goal>
}

class RemoteGroupsData(
    private val groups: GroupRepository,
    private val goals: GoalRepository,
    private val profiles: ProfileRepository
) : GroupsData {
    override suspend fun displayName() = profiles.displayName()

    override suspend fun setDisplayName(name: String) = profiles.setDisplayName(name)

    override suspend fun myGroups() = groups.myGroups()

    override suspend fun createGroup(name: String, emoji: String) = groups.createGroup(name, emoji)

    override suspend fun joinGroup(code: String) = groups.joinGroup(code)

    override suspend fun members(groupId: String) = groups.members(groupId)

    override suspend fun templates() = goals.templates()

    override suspend fun goals(groupId: String) = goals.activeAndReachedGoals(groupId)

    override suspend fun goalProgress(groupId: String) = goals.goalProgress(groupId)

    override suspend fun startGoal(groupId: String, templateId: String, durationDays: Int?, requiredDays: Int?) =
        goals.startGoal(groupId, templateId, durationDays = durationDays, requiredDays = requiredDays)
}
