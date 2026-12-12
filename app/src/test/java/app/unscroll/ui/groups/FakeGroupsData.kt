package app.unscroll.ui.groups

import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.data.remote.model.GoalTemplate
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.model.Member
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** In-memory groups. [failures] makes the named call fail; [calls] records the writes. */
class FakeGroupsData : GroupsData {
    var name: String? = null
    val groups = mutableListOf<Group>()
    val members = mutableListOf<Member>()
    val templates = mutableListOf<GoalTemplate>()
    val goals = mutableListOf<Goal>()
    val progress = mutableMapOf<String, Int>()
    val failures = mutableMapOf<String, RemoteError.Kind>()
    val calls = mutableListOf<String>()

    /** Holds back writes until completed, like a slow network. */
    var writeGate: CompletableDeferred<Unit>? = null

    /** Runs after a goal was started, to fail what comes next. */
    var afterStart: () -> Unit = {}

    private fun <T> answer(call: String, value: () -> T): Result<T> =
        failures[call]?.let { Result.failure(RemoteError(it)) } ?: Result.success(value())

    private suspend fun <T> write(call: String, record: String, value: () -> T): Result<T> {
        calls += record
        writeGate?.await()
        return answer(call, value)
    }

    override suspend fun displayName() = answer("displayName") { name }

    override suspend fun setDisplayName(name: String) =
        write("setDisplayName", "setDisplayName:$name") { this.name = name }

    override suspend fun myGroups() = answer("myGroups") { groups.toList() }

    override suspend fun createGroup(name: String, emoji: String) =
        write("createGroup", "createGroup:$name:$emoji") { group("new", name, emoji).also { groups += it } }

    override suspend fun joinGroup(code: String) = write("joinGroup", "joinGroup:$code") { "joined" }

    override suspend fun members(groupId: String) = answer("members") { members.toList() }

    override suspend fun templates() = answer("templates") { templates.toList() }

    override suspend fun goals(groupId: String) = answer("goals") { goals.toList() }

    override suspend fun goalProgress(groupId: String) = answer("goalProgress") { progress.toMap() }

    override suspend fun startGoal(groupId: String, templateId: String, durationDays: Int?, requiredDays: Int?) = write(
        "startGoal",
        "startGoal:$groupId:$templateId" + if (durationDays == null) "" else ":$durationDays:$requiredDays"
    ) {
        goal("goal_${goals.size}", templateId, LocalDate.of(2026, 12, 12)).also {
            goals += it
            afterStart()
        }
    }
}

fun group(id: String, name: String = "Night Owls", emoji: String? = "🦉") =
    Group(id, name, emoji, "ABC234", Instant.parse("2026-12-01T10:00:00Z"))

fun template(id: String = "instagram_max_1h") = GoalTemplate(
    id = id,
    metricType = "app_max_minutes",
    params = instagramParams(),
    titleKey = "goal_title_$id",
    defaultDurationDays = 7,
    defaultRequiredDays = 5
)

fun goal(id: String, templateId: String, startDate: LocalDate, status: GoalStatus = GoalStatus.ACTIVE) = Goal(
    id = id,
    groupId = "g1",
    templateId = templateId,
    metricType = "app_max_minutes",
    params = instagramParams(),
    startDate = startDate,
    durationDays = 7,
    requiredDays = 5,
    successRule = "all_members_same_day",
    status = status
)

private fun instagramParams(): JsonObject = buildJsonObject {
    put("package", "com.instagram.android")
    put("maxMinutes", 60)
}
