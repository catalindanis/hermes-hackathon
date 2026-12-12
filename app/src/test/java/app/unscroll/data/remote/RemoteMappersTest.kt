package app.unscroll.data.remote

import app.unscroll.data.remote.dto.FeedEventDto
import app.unscroll.data.remote.dto.GoalTemplateDto
import app.unscroll.data.remote.dto.GroupDto
import app.unscroll.data.remote.dto.GroupGoalDto
import app.unscroll.data.remote.dto.GroupMemberDto
import app.unscroll.data.remote.dto.ProfileNameDto
import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.data.remote.model.ReactionKind
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

/** DTO JSON as PostgREST sends it -> domain models. */
class RemoteMappersTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val me = "11111111-2222-4333-8444-555555555555"
    private val friend = "99999999-2222-4333-8444-555555555555"

    @Test
    fun timestampsWithAnOffsetOrAZAreParsed() {
        val offset = json.decodeFromString<GroupDto>(group("2026-12-12T12:30:00.123456+02:00"))
        val zulu = json.decodeFromString<GroupDto>(group("2026-12-12T10:30:00Z"))

        assertEquals(Instant.parse("2026-12-12T10:30:00.123456Z"), offset.toDomain().createdAt)
        assertEquals(Instant.parse("2026-12-12T10:30:00Z"), zulu.toDomain().createdAt)
    }

    @Test
    fun aGroupKeepsItsEmojiAndInviteCode() {
        val mapped = json.decodeFromString<GroupDto>(group("2026-12-12T10:30:00Z")).toDomain()

        assertEquals("Night Owls", mapped.name)
        assertEquals("🦉", mapped.emoji)
        assertEquals("K7M2QX", mapped.inviteCode)
        assertNull(json.decodeFromString<GroupDto>(group("2026-12-12T10:30:00Z").replace("\"🦉\"", "null")).emoji)
    }

    @Test
    fun membersGetTheirNamesAndAreMarkedWhenTheyAreMe() {
        val rows = listOf(
            GroupMemberDto(me, Instant.parse("2026-12-12T10:00:00Z")),
            GroupMemberDto(friend, Instant.parse("2026-12-12T11:00:00Z")),
            GroupMemberDto("77777777-0000-4000-8000-000000000000", Instant.parse("2026-12-12T12:00:00Z"))
        )
        val names = listOf(ProfileNameDto(me, " Ana "), ProfileNameDto(friend, null))

        val members = rows.toMembers(names, myId = me)

        // Trimmed name, a profile without a name, and a person with no profile row at all.
        assertEquals(listOf("Ana", null, null), members.map { it.displayName })
        assertEquals(listOf(true, false, false), members.map { it.isMe })
        assertEquals(rows.map { it.joinedAt }, members.map { it.joinedAt })
    }

    @Test
    fun aTemplateKeepsItsParamsAsJson() {
        val dto = json.decodeFromString<GoalTemplateDto>(
            """{"id":"social_max_3h","metric_type":"category_max_minutes",
                "params":{"category":"social","maxMinutes":180},"title_key":"goal_title_social_max_3h",
                "default_duration_days":7,"default_required_days":5,"success_rule":"all_members_same_day","active":true}"""
        )

        val template = dto.toDomain()

        assertEquals("category_max_minutes", template.metricType)
        assertEquals(JsonPrimitive(180), template.params["maxMinutes"])
        assertEquals(JsonPrimitive("social"), template.params["category"])
    }

    @Test
    fun aGoalKnowsItsWindowAndItsMetric() {
        val goal = json.decodeFromString<GroupGoalDto>(
            goal("active", embedded = ""","goal_templates":{"metric_type":"curfew"}""")
        )
            .toDomain()

        assertEquals("curfew", goal.metricType)
        assertEquals(GoalStatus.ACTIVE, goal.status)
        assertEquals(LocalDate.of(2026, 12, 12), goal.startDate)
        assertEquals(LocalDate.of(2026, 12, 18), goal.lastDay)
        assertTrue(LocalDate.of(2026, 12, 12) in goal)
        assertTrue(LocalDate.of(2026, 12, 18) in goal)
        assertFalse(LocalDate.of(2026, 12, 11) in goal)
        assertFalse(LocalDate.of(2026, 12, 19) in goal)
    }

    @Test
    fun aGoalWithoutItsTemplateHasNoMetricAndAnUnknownStatusCountsAsEnded() {
        val goal = json.decodeFromString<GroupGoalDto>(goal("paused", embedded = ",\"goal_templates\":null")).toDomain()

        assertNull(goal.metricType)
        assertEquals(GoalStatus.ENDED, goal.status)
        assertEquals(GoalStatus.SUCCEEDED, json.decodeFromString<GroupGoalDto>(goal("succeeded")).toDomain().status)
    }

    @Test
    fun aFeedEventCountsReactionsAndMarksTheOnesIGave() {
        val dto = json.decodeFromString<FeedEventDto>(
            """{"id":12,"group_id":"g","type":"group_progress","actor_id":null,
                "payload":{"goalId":"g1","daysDone":4,"daysNeeded":5},"created_at":"2026-12-12T10:00:00+00:00",
                "reactions":[{"user_id":"$me","kind":"fire"},{"user_id":"$friend","kind":"fire"},
                             {"user_id":"$friend","kind":"strong"},{"user_id":"$friend","kind":"heart"}]}"""
        )

        val item = dto.toDomain(me)

        assertEquals(12L, item.id)
        assertEquals("group_progress", item.type)
        assertNull(item.actorId)
        assertEquals(JsonPrimitive(4), item.payload["daysDone"])
        assertEquals(mapOf(ReactionKind.FIRE to 2, ReactionKind.STRONG to 1), item.reactions.counts)
        assertEquals(setOf(ReactionKind.FIRE), item.reactions.mine)
    }

    @Test
    fun anUnknownEventTypeAndAMissingPayloadAreKept() {
        val dto = json.decodeFromString<FeedEventDto>(
            """{"id":1,"group_id":"g","type":"brand_new_type","actor_id":"$friend","created_at":"2026-12-12T10:00:00Z"}"""
        )

        val item = dto.toDomain(me)

        assertEquals("brand_new_type", item.type)
        assertTrue(item.payload.isEmpty())
        assertEquals(0, item.reactions.counts.size)
        assertEquals(friend, item.actorId)
    }

    @Test
    fun reactionKindsRoundTripThroughTheirWireNames() {
        for (kind in ReactionKind.entries) assertEquals(kind, ReactionKind.fromWire(kind.wire))
        assertEquals(listOf("clap", "fire", "strong"), ReactionKind.entries.map { it.wire })
        assertNull(ReactionKind.fromWire("heart"))
    }

    private fun group(createdAt: String) =
        """{"id":"g1","name":"Night Owls","emoji":"🦉","invite_code":"K7M2QX","created_by":"$me","created_at":"$createdAt"}"""

    private fun goal(status: String, embedded: String = "") =
        """{"id":"goal1","group_id":"g1","template_id":"no_phone_after_11pm","params":{"from":"23:00","to":"05:00"},
            "start_date":"2026-12-12","duration_days":7,"required_days":5,"success_rule":"all_members_same_day",
            "status":"$status"$embedded}"""
}
