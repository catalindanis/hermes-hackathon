package app.unscroll.data.remote

import app.unscroll.data.remote.dto.CreateGroupArgs
import app.unscroll.data.remote.dto.DailyResultDto
import app.unscroll.data.remote.dto.EncouragementDto
import app.unscroll.data.remote.dto.GiftKindArgs
import app.unscroll.data.remote.dto.JoinGroupArgs
import app.unscroll.data.remote.dto.LeaveGroupArgs
import app.unscroll.data.remote.dto.PlanArgs
import app.unscroll.data.remote.dto.ReactionDto
import app.unscroll.data.remote.dto.RedeemGiftArgs
import app.unscroll.data.remote.dto.StartGoalArgs
import app.unscroll.data.remote.dto.SubmitWeeklyGainArgs
import app.unscroll.data.remote.dto.WeekArgs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.serializer
import org.junit.Test

/**
 * ADR 0004: only booleans, ids, a day and rounded half-hours leave the phone. Every DTO the app sends is listed here with
 * its exact field names, so adding a field (and above all one with minutes or a package name) fails this test and has
 * to be reviewed. Template and goal `params` are read from the server and are not on this list.
 */
class OutgoingDtoPrivacyTest {
    private val forbidden = listOf(
        "minute", "package", "pkg", "app_name", "duration_ms", "seconds", "usage", "session", "good_day", "stage"
    )

    private fun fields(serializer: KSerializer<*>): Set<String> = serializer.descriptor.elementNames.toSet()

    @Test
    fun theDailyResultHoldsOnlyTheBooleanAndItsKeys() {
        assertEquals(setOf("goal_id", "user_id", "day", "met", "show_name"), fields(serializer<DailyResultDto>()))
    }

    @Test
    fun theWeeklyGainHoldsOnlyRoundedHalfHours() {
        assertEquals(setOf("group_id", "week_start", "half_hours"), fields(serializer<SubmitWeeklyGainArgs>()))
        assertEquals(setOf("group_id", "week_start"), fields(serializer<WeekArgs>()))
    }

    @Test
    fun reactionsAndEncouragementsHoldOnlyIdsAndKeys() {
        assertEquals(setOf("event_id", "user_id", "kind"), fields(serializer<ReactionDto>()))
        assertEquals(setOf("group_id", "to_user", "template_key"), fields(serializer<EncouragementDto>()))
    }

    @Test
    fun groupAndGoalArgumentsHoldOnlyWhatTheRpcsTake() {
        assertEquals(setOf("name", "emoji"), fields(serializer<CreateGroupArgs>()))
        assertEquals(setOf("code"), fields(serializer<JoinGroupArgs>()))
        assertEquals(setOf("group_id"), fields(serializer<LeaveGroupArgs>()))
        // `params` are the numeric overrides of a template (a threshold the group chose), not what a person used.
        assertEquals(
            setOf("group_id", "template_id", "params", "duration", "required"),
            fields(serializer<StartGoalArgs>())
        )
    }

    @Test
    fun plusAndGiftCallsHoldOnlyAPlanAKindAndACode() {
        // ADR 0006: the server learns a plan id, a gift kind (which implies the stage was reached) and a gift code.
        // Never minutes, packages, good days or the mandarin's stage itself.
        assertEquals(setOf("plan_id"), fields(serializer<PlanArgs>()))
        assertEquals(setOf("kind"), fields(serializer<GiftKindArgs>()))
        assertEquals(setOf("code"), fields(serializer<RedeemGiftArgs>()))
    }

    @Test
    fun noOutgoingFieldIsNamedAfterUsage() {
        val all = listOf(
            serializer<DailyResultDto>(),
            serializer<SubmitWeeklyGainArgs>(),
            serializer<WeekArgs>(),
            serializer<ReactionDto>(),
            serializer<EncouragementDto>(),
            serializer<CreateGroupArgs>(),
            serializer<JoinGroupArgs>(),
            serializer<LeaveGroupArgs>(),
            serializer<StartGoalArgs>(),
            serializer<PlanArgs>(),
            serializer<GiftKindArgs>(),
            serializer<RedeemGiftArgs>()
        ).flatMap { fields(it) }

        for (field in all) {
            assertTrue(forbidden.none { field.contains(it) }, "outgoing field '$field' looks like usage data")
        }
    }
}
