package app.unscroll.data.remote.model

import java.time.Instant
import kotlinx.serialization.json.JsonObject

/** The reactions a person can give, with the value `reactions.kind` stores. */
enum class ReactionKind(val wire: String) {
    CLAP("clap"),
    FIRE("fire"),
    STRONG("strong");

    companion object {
        /** The kind stored as [wire], or null for a value this version of the app does not know. */
        fun fromWire(wire: String): ReactionKind? = entries.firstOrNull { it.wire == wire }
    }
}

/** How many people gave each reaction, and which ones the signed-in user gave. Never holds other people's ids. */
data class ReactionSummary(val counts: Map<ReactionKind, Int> = emptyMap(), val mine: Set<ReactionKind> = emptySet()) {
    fun count(kind: ReactionKind): Int = counts[kind] ?: 0
}

/**
 * One event of the bot feed. [type] stays a string so a newer server can send types this version does not know
 * (the renderers skip them), and [payload] holds only template and goal keys, a day and counts. A null [actorId]
 * is an event with a hidden name ("Someone in the group") or one made by the system.
 */
data class FeedItem(
    val id: Long,
    val groupId: String,
    val type: String,
    val actorId: String?,
    val payload: JsonObject,
    val createdAt: Instant,
    val reactions: ReactionSummary
)
