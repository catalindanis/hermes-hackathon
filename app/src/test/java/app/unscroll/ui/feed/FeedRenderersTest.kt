package app.unscroll.ui.feed

import app.unscroll.R
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.ReactionSummary
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

class FeedRenderersTest {
    private val names = mapOf("ana" to "🦊 Ana")
    private val goal = buildJsonObject {
        put("goalId", "g")
        put("templateId", "instagram_max_1h")
    }
    private val title = FeedArg.Key("goal_title_instagram_max_1h")

    private fun item(type: String, actorId: String? = null, payload: JsonObject = JsonObject(emptyMap())) =
        FeedItem(1, "group", type, actorId, payload, Instant.EPOCH, ReactionSummary())

    private fun JsonObject.with(vararg entries: Pair<String, Number>) = buildJsonObject {
        this@with.forEach { (key, value) -> put(key, value) }
        entries.forEach { (key, value) -> put(key, value) }
    }

    @Test
    fun memberJoinedNamesTheMember() {
        assertEquals(
            FeedLine(R.string.feed_member_joined, listOf(FeedArg.Plain("🦊 Ana"))),
            FeedRenderers.render(item("member_joined", actorId = "ana"), names)
        )
    }

    @Test
    fun aHiddenOrUnknownActorIsSomeoneInTheGroup() {
        val hidden = FeedRenderers.render(item("goal_met", actorId = null, payload = goal), names)
        val left = FeedRenderers.render(item("goal_met", actorId = "gone", payload = goal), names)

        assertEquals(FeedLine(R.string.feed_goal_met, listOf(FeedArg.Someone, title)), hidden)
        assertEquals(hidden, left)
    }

    @Test
    fun goalStartedNamesTheGoal() {
        assertEquals(
            FeedLine(R.string.feed_goal_started, listOf(FeedArg.Plain("🦊 Ana"), title)),
            FeedRenderers.render(item("goal_started", actorId = "ana", payload = goal), names)
        )
    }

    @Test
    fun groupProgressShowsTheDays() {
        val payload = goal.with("daysDone" to 4, "daysNeeded" to 5)

        assertEquals(
            FeedLine(R.string.feed_group_progress, listOf(title, FeedArg.Number(4), FeedArg.Number(5))),
            FeedRenderers.render(item("group_progress", payload = payload), names)
        )
    }

    @Test
    fun goalCompletedNamesTheGoal() {
        assertEquals(
            FeedLine(R.string.feed_goal_completed, listOf(title)),
            FeedRenderers.render(item("goal_completed", payload = goal.with("daysDone" to 5, "daysNeeded" to 5)), names)
        )
    }

    @Test
    fun weeklyRecapShowsTheHours() {
        val payload = buildJsonObject {
            put("weekStart", "2026-12-07")
            put("hoursGained", 4.5)
        }

        assertEquals(
            FeedLine(R.string.feed_weekly_recap, listOf(FeedArg.Hours(4.5))),
            FeedRenderers.render(item("weekly_recap", payload = payload), names)
        )
    }

    @Test
    fun unknownTypesAndIncompletePayloadsAreSkipped() {
        assertNull(FeedRenderers.render(item("streak_lost"), names))
        assertNull(FeedRenderers.render(item("goal_met", actorId = "ana"), names))
        assertNull(FeedRenderers.render(item("group_progress", payload = goal), names))
        assertNull(FeedRenderers.render(item("weekly_recap"), names))
    }

    @Test
    fun everyServerEventTypeHasARenderer() {
        val types =
            setOf("member_joined", "goal_started", "goal_met", "group_progress", "goal_completed", "weekly_recap")

        assertEquals(types, FeedRenderers.byType.keys)
    }
}
