package app.unscroll.data.remote

import app.unscroll.data.remote.dto.FeedEventDto
import app.unscroll.data.remote.dto.GoalTemplateDto
import app.unscroll.data.remote.dto.GroupDto
import app.unscroll.data.remote.dto.GroupGoalDto
import app.unscroll.data.remote.dto.GroupMemberDto
import app.unscroll.data.remote.dto.ProfileNameDto
import app.unscroll.data.remote.dto.ProgressEventDto
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.data.remote.model.GoalTemplate
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.model.Member
import app.unscroll.data.remote.model.ReactionKind
import app.unscroll.data.remote.model.ReactionSummary
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

// DTO -> domain. Plain functions, no Android: they are covered by RemoteMappersTest.

internal fun GroupDto.toDomain() = Group(id, name, emoji, inviteCode, createdAt)

/** Joins the member rows with their profile names. A person without a profile row (or name) has a null name. */
internal fun List<GroupMemberDto>.toMembers(names: List<ProfileNameDto>, myId: String): List<Member> {
    val byId = names.associate { it.id to it.displayName?.trim()?.takeIf(String::isNotEmpty) }
    return map { Member(it.userId, byId[it.userId], it.joinedAt, isMe = it.userId == myId) }
}

internal fun GoalTemplateDto.toDomain() =
    GoalTemplate(id, metricType, params, titleKey, defaultDurationDays, defaultRequiredDays)

internal fun GroupGoalDto.toDomain() = Goal(
    id = id,
    groupId = groupId,
    templateId = templateId,
    metricType = template?.metricType,
    params = params,
    startDate = startDate,
    durationDays = durationDays,
    requiredDays = requiredDays,
    successRule = successRule,
    status = goalStatus(status)
)

/** A status this version does not know counts as ended, so the app never evaluates a goal it can't describe. */
private fun goalStatus(value: String): GoalStatus = when (value) {
    "active" -> GoalStatus.ACTIVE
    "succeeded" -> GoalStatus.SUCCEEDED
    else -> GoalStatus.ENDED
}

internal fun FeedEventDto.toDomain(myId: String): FeedItem {
    val known = reactions.mapNotNull { row -> ReactionKind.fromWire(row.kind)?.let { it to row.userId } }
    return FeedItem(
        id = id,
        groupId = groupId,
        type = type,
        actorId = actorId,
        payload = payload,
        createdAt = createdAt,
        reactions = ReactionSummary(
            counts = known.groupingBy { it.first }.eachCount(),
            mine = known.filter { it.second == myId }.mapTo(mutableSetOf()) { it.first }
        )
    )
}

/** Counted days by goal id: the highest `daysDone` among the events. Events without both values are skipped. */
internal fun List<ProgressEventDto>.toProgress(): Map<String, Int> = mapNotNull { event ->
    val goalId = (event.payload["goalId"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val days = (event.payload["daysDone"] as? JsonPrimitive)?.intOrNull
    if (goalId == null || days == null) null else goalId to days
}.groupBy({ it.first }, { it.second }).mapValues { (_, days) -> days.max() }
