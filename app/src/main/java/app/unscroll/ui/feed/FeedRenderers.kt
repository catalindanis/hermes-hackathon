package app.unscroll.ui.feed

import androidx.annotation.StringRes
import app.unscroll.R
import app.unscroll.data.remote.model.FeedItem
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** A value to put into a feed template. The screen turns each one into text. */
sealed interface FeedArg {
    /** Text to show as it is, such as a member's name. */
    data class Plain(val text: String) : FeedArg

    /** A string key, such as a goal title. */
    data class Key(val key: String) : FeedArg

    data class Number(val value: Int) : FeedArg

    /** Hours with at most one decimal, such as 4.5. */
    data class Hours(val value: Double) : FeedArg

    /** "Someone in the group": a hidden name, or a person who has left. */
    data object Someone : FeedArg
}

/** One feed line: a string template and its arguments, in order. */
data class FeedLine(@StringRes val template: Int, val args: List<FeedArg>)

/** Turns an event into its line, or null when the payload lacks what the line needs. */
typealias FeedRenderer = (item: FeedItem, actor: FeedArg) -> FeedLine?

/**
 * One renderer per `feed_events.type`. A type without one (from a newer server) is skipped. The actor is passed
 * in, already resolved to a name or [FeedArg.Someone].
 */
object FeedRenderers {
    val byType: Map<String, FeedRenderer> = mapOf(
        "member_joined" to { _, actor -> FeedLine(R.string.feed_member_joined, listOf(actor)) },
        "goal_started" to { item, actor ->
            item.goalTitle()?.let { FeedLine(R.string.feed_goal_started, listOf(actor, it)) }
        },
        "goal_met" to { item, actor ->
            item.goalTitle()?.let { FeedLine(R.string.feed_goal_met, listOf(actor, it)) }
        },
        "group_progress" to { item, _ ->
            both(item.number("daysDone"), item.number("daysNeeded"))?.let { (done, needed) ->
                item.goalTitle()?.let { FeedLine(R.string.feed_group_progress, listOf(it, done, needed)) }
            }
        },
        "goal_completed" to { item, _ ->
            item.goalTitle()?.let { FeedLine(R.string.feed_goal_completed, listOf(it)) }
        },
        "weekly_recap" to { item, _ ->
            (item.payload["hoursGained"] as? JsonPrimitive)?.doubleOrNull?.let {
                FeedLine(R.string.feed_weekly_recap, listOf(FeedArg.Hours(it)))
            }
        }
    )

    /**
     * The line for [item], or null to skip it. [names] maps member ids to names; an actor that is missing (hidden,
     * or no longer a member) is "Someone in the group".
     */
    fun render(item: FeedItem, names: Map<String, String>): FeedLine? {
        val actor = item.actorId?.let(names::get)?.let(FeedArg::Plain) ?: FeedArg.Someone
        return byType[item.type]?.invoke(item, actor)
    }
}

/** Goal events carry `templateId`; its title key follows the `goal_title_<id>` pattern of the templates. */
private fun FeedItem.goalTitle(): FeedArg? =
    (payload["templateId"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { FeedArg.Key("goal_title_$it") }

private fun FeedItem.number(key: String): FeedArg? =
    (payload[key] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.let(FeedArg::Number)

private fun both(first: FeedArg?, second: FeedArg?): Pair<FeedArg, FeedArg>? =
    if (first == null || second == null) null else first to second
