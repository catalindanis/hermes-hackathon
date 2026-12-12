package app.unscroll.data.remote.dto

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonObject

// The wire shapes of the Supabase tables and RPCs (docs/architecture.md, "Remote data model").
//
// Privacy (ADR 0004): the DTOs the app SENDS are the "Outgoing" ones below. They hold ids, a day, `met`, `show_name`,
// a week start, rounded half-hours, a reaction kind and a string key, and nothing else: no minutes, no package names.
// `OutgoingDtoPrivacyTest` pins their field names. The others are only read.

/** `timestamptz` as PostgREST writes it, for example `2026-12-12T10:00:00.123456+00:00`. */
internal object InstantAsOffsetSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("OffsetInstant", PrimitiveKind.STRING)

    // Instant.parse only takes a trailing Z before JDK 12, and Android API 26 is below that.
    override fun deserialize(decoder: Decoder): Instant = OffsetDateTime.parse(decoder.decodeString()).toInstant()

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
}

/** `date` as `2026-12-12`. */
internal object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
}

private val NO_JSON = JsonObject(emptyMap())

// --- Incoming -------------------------------------------------------------------------------------------------------

@Serializable
internal data class GroupDto(
    val id: String,
    val name: String,
    val emoji: String? = null,
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("created_at")
    @Serializable(with = InstantAsOffsetSerializer::class)
    val createdAt: Instant
)

@Serializable
internal data class GroupMemberDto(
    @SerialName("user_id") val userId: String,
    @SerialName("joined_at")
    @Serializable(with = InstantAsOffsetSerializer::class)
    val joinedAt: Instant
)

@Serializable
internal data class ProfileNameDto(val id: String, @SerialName("display_name") val displayName: String? = null)

@Serializable
internal data class GoalTemplateDto(
    val id: String,
    @SerialName("metric_type") val metricType: String,
    val params: JsonObject = NO_JSON,
    @SerialName("title_key") val titleKey: String,
    @SerialName("default_duration_days") val defaultDurationDays: Int,
    @SerialName("default_required_days") val defaultRequiredDays: Int
)

/** `goal_templates(metric_type)` embedded in a `group_goals` select. Null when the template is no longer active. */
@Serializable
internal data class TemplateMetricDto(@SerialName("metric_type") val metricType: String)

@Serializable
internal data class GroupGoalDto(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("template_id") val templateId: String,
    val params: JsonObject = NO_JSON,
    @SerialName("start_date")
    @Serializable(with = LocalDateSerializer::class)
    val startDate: LocalDate,
    @SerialName("duration_days") val durationDays: Int,
    @SerialName("required_days") val requiredDays: Int,
    @SerialName("success_rule") val successRule: String,
    val status: String,
    @SerialName("goal_templates") val template: TemplateMetricDto? = null
)

/** One row of `my_plus()`: until when the person has Plus and how they got it (`demo` or `gift`). */
@Serializable
internal data class PlusRowDto(
    @SerialName("plus_until")
    @Serializable(with = InstantAsOffsetSerializer::class)
    val plusUntil: Instant,
    val source: String
)

/** A gift code as `create_gift_code` (no `redeemed`) and `my_gift_codes` (with it) return it. */
@Serializable
internal data class GiftCodeDto(val code: String, val kind: String, val days: Int, val redeemed: Boolean = false)

/** The payload of a `group_progress` or `goal_completed` feed event: only a goal key and counts are read. */
@Serializable
internal data class ProgressEventDto(val payload: JsonObject = NO_JSON)

/** One reaction embedded in a feed select. */
@Serializable
internal data class ReactionRowDto(@SerialName("user_id") val userId: String, val kind: String)

@Serializable
internal data class FeedEventDto(
    val id: Long,
    @SerialName("group_id") val groupId: String,
    val type: String,
    @SerialName("actor_id") val actorId: String? = null,
    val payload: JsonObject = NO_JSON,
    @SerialName("created_at")
    @Serializable(with = InstantAsOffsetSerializer::class)
    val createdAt: Instant,
    val reactions: List<ReactionRowDto> = emptyList()
)

/** Who made a feed event, to tell whether a reaction is on the signed-in user's own event. */
@Serializable
internal data class FeedEventOwnerDto(
    val id: Long,
    @SerialName("group_id") val groupId: String,
    @SerialName("actor_id") val actorId: String? = null
)

// --- Outgoing -------------------------------------------------------------------------------------------------------

/** Upserted into `daily_results`: whether the day met the goal, never how long anything was used. */
@Serializable
internal data class DailyResultDto(
    @SerialName("goal_id") val goalId: String,
    @SerialName("user_id") val userId: String,
    @Serializable(with = LocalDateSerializer::class) val day: LocalDate,
    val met: Boolean,
    @SerialName("show_name") val showName: Boolean
)

@Serializable
internal data class ReactionDto(
    @SerialName("event_id") val eventId: Long,
    @SerialName("user_id") val userId: String,
    val kind: String
)

/** Inserted into `encouragements`. `template_key` is a string key, never free text. `from_user` is filled by the server. */
@Serializable
internal data class EncouragementDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("to_user") val toUser: String,
    @SerialName("template_key") val templateKey: String
)

// RPC arguments. The parameter names are the SQL function's, so they must not be renamed.

@Serializable
internal data class CreateGroupArgs(val name: String, val emoji: String?)

@Serializable
internal data class JoinGroupArgs(val code: String)

@Serializable
internal data class LeaveGroupArgs(@SerialName("group_id") val groupId: String)

/** `demo_subscribe(plan_id)`: `plus` or `organisation`. There is no payment of any kind. */
@Serializable
internal data class PlanArgs(@SerialName("plan_id") val planId: String)

/** `create_gift_code(kind)`: `week` or `month`. */
@Serializable
internal data class GiftKindArgs(val kind: String)

/** `redeem_gift_code(code)`: the code as typed; the server ignores case and spaces. */
@Serializable
internal data class RedeemGiftArgs(val code: String)

@Serializable
internal data class StartGoalArgs(
    @SerialName("group_id") val groupId: String,
    @SerialName("template_id") val templateId: String,
    val params: Map<String, Int>?,
    val duration: Int?,
    val required: Int?
)

@Serializable
internal data class SubmitWeeklyGainArgs(
    @SerialName("group_id") val groupId: String,
    @SerialName("week_start")
    @Serializable(with = LocalDateSerializer::class)
    val weekStart: LocalDate,
    @SerialName("half_hours") val halfHours: Int
)

/** Arguments of `group_weekly_gain` and `post_weekly_recap`. */
@Serializable
internal data class WeekArgs(
    @SerialName("group_id") val groupId: String,
    @SerialName("week_start")
    @Serializable(with = LocalDateSerializer::class)
    val weekStart: LocalDate
)
