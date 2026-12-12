package app.unscroll.data.remote

import app.unscroll.data.remote.model.ReactionKind
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A raw change that may become a friend notification. Only ids and keys, never text written by a person. */
sealed interface FriendChange {
    /** A row of `encouragements` addressed to the signed-in user. */
    data class Encouraged(val id: Long, val groupId: String, val templateKey: String) : FriendChange

    /** A row of `reactions` in one of the user's groups (it may be on anyone's event, and by anyone). */
    data class Reacted(val eventId: Long, val userId: String, val kind: ReactionKind) : FriendChange
}

/** Where live friend changes come from. A seam so [FriendsRepository] can be tested without a Realtime connection. */
fun interface FriendChangeSource {
    /**
     * Changes for [userId] until the collector stops. Fails when the channel can't join, so the caller can listen
     * again. Once joined, supabase-kt reconnects the socket and rejoins the channel by itself after a network loss.
     */
    fun changes(userId: String): Flow<FriendChange>
}

/**
 * Supabase Realtime: INSERT on `encouragements` filtered by `to_user`, and INSERT on `reactions` without a filter
 * (that table has no `group_id`; row level security limits it to the caller's groups). Reaction DELETEs are not
 * subscribed to: Realtime does not apply row level security to deletes.
 *
 * Realtime needs a socket, so this class is checked on two devices (see the PR), not in unit tests.
 */
class RealtimeFriendChangeSource(
    private val provider: SupabaseProvider,
    /** How long the first join may take. supabase-kt leaves a join the server refused in SUBSCRIBING for ever. */
    private val joinTimeout: Duration
) : FriendChangeSource {
    private val topics = AtomicLong()

    override fun changes(userId: String): Flow<FriendChange> = channelFlow {
        val client = provider.client ?: return@channelFlow
        val realtime = client.realtime
        // A fresh topic: a reused channel can't take new filters after it joined. No user id: the library logs topics.
        val channel = realtime.channel("friends:${topics.incrementAndGet()}")
        val encouragements = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "encouragements"
            filter("to_user", FilterOperator.EQ, userId)
        }
        val reactions = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "reactions" }
        try {
            launch { encouragements.collect { insert -> insert.record.toEncouraged()?.let { send(it) } } }
            launch { reactions.collect { insert -> insert.record.toReacted()?.let { send(it) } } }
            withTimeoutOrNull(joinTimeout) { channel.subscribe(blockUntilSubscribed = true) }
                ?: throw IOException("Friends channel did not join")
            // Rejoins after a reconnect are the library's job (see RealtimeFeedChangeSource).
            awaitCancellation()
        } finally {
            // Also runs when the collector left during subscribe() or subscribe() failed: never leave a joined channel.
            withContext(NonCancellable) {
                runCatching { channel.unsubscribe() }
                runCatching { realtime.removeChannel(channel) }
            }
        }
    }

    private fun JsonObject.string(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull

    private fun JsonObject.toEncouraged(): FriendChange.Encouraged? {
        val id = get("id")?.jsonPrimitive?.longOrNull ?: return null
        return FriendChange.Encouraged(id, string("group_id") ?: return null, string("template_key") ?: return null)
    }

    private fun JsonObject.toReacted(): FriendChange.Reacted? {
        val eventId = get("event_id")?.jsonPrimitive?.longOrNull ?: return null
        val kind = ReactionKind.fromWire(string("kind") ?: return null) ?: return null
        return FriendChange.Reacted(eventId, string("user_id") ?: return null, kind)
    }
}
