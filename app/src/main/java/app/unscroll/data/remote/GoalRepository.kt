package app.unscroll.data.remote

import app.unscroll.data.remote.dto.DailyResultDto
import app.unscroll.data.remote.dto.GoalTemplateDto
import app.unscroll.data.remote.dto.GroupGoalDto
import app.unscroll.data.remote.dto.ProgressEventDto
import app.unscroll.data.remote.dto.StartGoalArgs
import app.unscroll.data.remote.dto.SubmitWeeklyGainArgs
import app.unscroll.data.remote.dto.TemplateMetricDto
import app.unscroll.data.remote.dto.WeekArgs
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.model.GoalTemplate
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import io.github.jan.supabase.postgrest.rpc
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Goal templates, group goals, the caller's daily results and the weekly gain RPCs of `0004_goals_feed.sql`.
 *
 * Privacy (ADR 0004): about the person, only a goal id, a day, `met`, `show_name`, a week start and rounded half-hours
 * are sent. The one thing the group chooses is the numeric target of a new goal (see [startGoal]): a number the group
 * agreed on, never a measurement and never text. Nothing here takes a package name or anyone's usage.
 */
class GoalRepository(provider: SupabaseProvider, auth: AuthRepository) {
    private val remote = RemoteSession(provider, auth)

    /** The active goal templates, in id order. Their `params` are catalog data the device evaluates against. */
    suspend fun templates(): Result<List<GoalTemplate>> = remote.run { client, _ ->
        client.postgrest.from("goal_templates")
            .select {
                filter { eq("active", true) }
                order("id", Order.ASCENDING)
            }
            .decodeList<GoalTemplateDto>()
            .map { it.toDomain() }
    }

    /**
     * Starts [templateId] in [groupId] today (server date). [params] may override only the template's numeric values
     * (whole numbers 1..1440, the group's chosen target such as `maxMinutes`, so text can't be sent); [durationDays] and [requiredDays] default to the template's. Fails with
     * [RemoteError.Kind.TOO_MANY_GOALS] when the group is at its cap and [RemoteError.Kind.INVALID_GOAL] for a bad
     * template or number.
     */
    suspend fun startGoal(
        groupId: String,
        templateId: String,
        params: Map<String, Int>? = null,
        durationDays: Int? = null,
        requiredDays: Int? = null
    ): Result<Goal> = remote.run { client, _ ->
        val goal = client.postgrest
            .rpc("start_goal", StartGoalArgs(groupId, templateId, params, durationDays, requiredDays))
            .decodeAs<GroupGoalDto>()
            .toDomain()
        // The RPC returns the bare row: add the template's metric so the goal can be evaluated like one from activeGoals.
        val metric = client.postgrest.from("goal_templates")
            .select(Columns.list("metric_type")) { filter { eq("id", templateId) } }
            .decodeSingleOrNull<TemplateMetricDto>()
        goal.copy(metricType = metric?.metricType)
    }

    /**
     * The goals with status `active` in the caller's groups, or only in [groupId], oldest first. A goal whose window
     * has passed stays `active` until the group starts another one, so use [Goal.lastDay]: the last day still has to be
     * evaluated after midnight. [Goal.metricType] is null when its template has been switched off.
     */
    suspend fun activeGoals(groupId: String? = null): Result<List<Goal>> = goals {
        eq("status", "active")
        if (groupId != null) eq("group_id", groupId)
    }

    /**
     * The goals of [groupId] that are `active` or already `succeeded`, oldest first, so a screen can still show a goal
     * the group has just reached. Old succeeded goals are included: check [Goal.lastDay].
     */
    suspend fun activeAndReachedGoals(groupId: String): Result<List<Goal>> = goals {
        eq("group_id", groupId)
        isIn("status", listOf("active", "succeeded"))
    }

    private suspend fun goals(matching: PostgrestFilterBuilder.() -> Unit): Result<List<Goal>> =
        remote.run { client, _ ->
            client.postgrest.from("group_goals")
                .select(Columns.raw("*,goal_templates(metric_type)")) {
                    filter { matching() }
                    order("start_date", Order.ASCENDING)
                }
                .decodeList<GroupGoalDto>()
                .map { it.toDomain() }
        }

    /**
     * The days each goal of [groupId] has counted so far, by goal id. `daily_results` are private, so this reads the
     * progress events of the feed. A goal without one yet is not in the map.
     */
    suspend fun goalProgress(groupId: String): Result<Map<String, Int>> = remote.run { client, _ ->
        client.postgrest.from("feed_events")
            .select(Columns.list("payload")) {
                filter {
                    eq("group_id", groupId)
                    isIn("type", listOf("group_progress", "goal_completed"))
                }
                order("id", Order.DESCENDING)
                limit(PROGRESS_EVENTS)
            }
            .decodeList<ProgressEventDto>()
            .toProgress()
    }

    /**
     * Saves whether [day] met the goal. Sending the same day again is fine, and a day that was met stays met on the
     * server. [showName] false makes the feed say "Someone in the group". Days outside the goal's window are refused.
     */
    suspend fun submitDailyResult(goalId: String, day: LocalDate, met: Boolean, showName: Boolean): Result<Unit> =
        remote.run { client, userId ->
            client.postgrest.from("daily_results").upsert(DailyResultDto(goalId, userId, day, met, showName))
            Unit
        }

    /** Saves the caller's gain for the week starting [weekStart] (a Monday), in rounded half-hours, 0..336. */
    suspend fun submitWeeklyGain(groupId: String, weekStart: LocalDate, halfHours: Int): Result<Unit> =
        remote.run { client, _ ->
            client.postgrest.rpc("submit_weekly_gain", SubmitWeeklyGainArgs(groupId, weekStart, halfHours))
            Unit
        }

    /** The group's half-hours gained in that week, or null until the weekly recap has been posted. */
    suspend fun groupWeeklyGain(groupId: String, weekStart: LocalDate): Result<Int?> = remote.run { client, _ ->
        // The function returns an int or null (JSON `null`), which decodeAs<Int> would refuse.
        val body = client.postgrest.rpc("group_weekly_gain", WeekArgs(groupId, weekStart)).data
        Json.parseToJsonElement(body).jsonPrimitive.intOrNull
    }

    /** Posts the week's recap once enough members submitted. True when the recap exists, false while it can't yet. */
    suspend fun postWeeklyRecap(groupId: String, weekStart: LocalDate): Result<Boolean> = remote.run { client, _ ->
        client.postgrest.rpc("post_weekly_recap", WeekArgs(groupId, weekStart)).decodeAs<Boolean>()
    }

    private companion object {
        /** Far more progress events than the active goals of a group can write. */
        const val PROGRESS_EVENTS = 200L
    }
}
