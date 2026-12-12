package app.unscroll.data.remote

import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** What the feed has to react to. The payload of a change is not used: the feed is read again instead. */
sealed interface FeedChange {
    /** The live connection joined, now or again after a reconnect. Anything missed before it is picked up by a read. */
    data object Connected : FeedChange

    /** A new event was added to the group's feed. */
    data object EventAdded : FeedChange

    /** Someone reacted to the event with this id (it may belong to another of the caller's groups). */
    data class Reacted(val eventId: Long) : FeedChange
}

/** Where live feed changes come from. A seam so [FeedRepository] can be tested without a Realtime connection. */
fun interface FeedChangeSource {
    /** Changes for [groupId] until the collector stops. Fails or ends when there is no live connection (the feed then stays without live updates until it is collected again). */
    fun changes(groupId: String): Flow<FeedChange>
}

/**
 * Supabase Realtime. INSERT on `feed_events` filtered by group, and INSERT on `reactions` without a filter (that table
 * has no `group_id`; row level security limits it to the caller's groups). Reaction DELETEs are not subscribed to:
 * Realtime does not apply row level security to deletes, so every phone would hear every group's removals.
 *
 * Realtime needs a socket, so this class is checked on two devices (see the PR), not in unit tests.
 */
class RealtimeFeedChangeSource(private val provider: SupabaseProvider) : FeedChangeSource {
    private val topics = AtomicLong()

    override fun changes(groupId: String): Flow<FeedChange> = channelFlow {
        val client = provider.client ?: return@channelFlow
        val realtime = client.realtime
        // A channel with the same topic would be reused, and filters can't be added after it joined: use a fresh one.
        val channel = realtime.channel("feed:$groupId:${topics.incrementAndGet()}")
        val events = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "feed_events"
            filter("group_id", FilterOperator.EQ, groupId)
        }
        val reactions = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "reactions" }
        try {
            launch { events.collect { send(FeedChange.EventAdded) } }
            launch {
                reactions.collect { insert ->
                    insert.record["event_id"]?.jsonPrimitive?.longOrNull?.let { send(FeedChange.Reacted(it)) }
                }
            }
            // Every (re)join says so, so a read picks up what arrived while the socket was down.
            launch {
                channel.status.collect {
                    if (it ==
                        RealtimeChannel.Status.SUBSCRIBED
                    ) {
                        send(FeedChange.Connected)
                    }
                }
            }
            channel.subscribe(blockUntilSubscribed = true)
            awaitCancellation()
        } finally {
            // Also runs when the collector left during subscribe() or subscribe() failed: never leave a joined channel.
            withContext(NonCancellable) {
                runCatching { channel.unsubscribe() }
                runCatching { realtime.removeChannel(channel) }
            }
        }
    }
}
