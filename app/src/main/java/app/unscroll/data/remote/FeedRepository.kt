package app.unscroll.data.remote

import app.unscroll.data.remote.dto.EncouragementDto
import app.unscroll.data.remote.dto.FeedEventDto
import app.unscroll.data.remote.dto.ReactionDto
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.ReactionKind
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

/**
 * The group's bot feed, reactions and Encourage. Writes go through plain inserts and deletes on `reactions` and
 * `encouragements` (the only feed tables a client may write); events come from triggers and RPCs on the server.
 */
class FeedRepository(
    provider: SupabaseProvider,
    private val auth: AuthRepository,
    private val changes: FeedChangeSource = RealtimeFeedChangeSource(provider)
) {
    private val remote = RemoteSession(provider, auth)

    // Our own writes and refresh() ask every open feed to read again.
    private val localChanges =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * The newest [limit] events of [groupId], newest first, each with its reaction counts. It emits once for the first
     * read and again after every live change: a new event, a reaction on an event that is on screen, a reconnect, the
     * caller's own [react] / [unreact], and [refresh]. Each emission is a [Result]: a failed read (offline, no network)
     * is a failure and the flow stays open, so the next change or [refresh] can recover. Without a live connection the
     * feed still works but only changes on [refresh] and the caller's own reactions. Reactions removed by other people
     * are not pushed (Realtime does not apply row level security to deletes), so they show up on the next read.
     */
    fun feed(groupId: String, limit: Int = DEFAULT_LIMIT): Flow<Result<List<FeedItem>>> = channelFlow {
        val refresh = Channel<Unit>(Channel.CONFLATED)
        val shownIds = AtomicReference<Set<Long>>(emptySet())
        launch {
            // The socket must join as the signed-in user (the anon role can read nothing), so sign in first.
            if (auth.ensureSignedIn().isFailure) return@launch
            changes.changes(groupId)
                // A failing connection must not take the feed down: keep what we have.
                .catch { }
                .collect { change ->
                    val worthARead = when (change) {
                        FeedChange.Connected, FeedChange.EventAdded -> true
                        is FeedChange.Reacted -> change.eventId in shownIds.get()
                    }
                    if (worthARead) refresh.trySend(Unit)
                }
        }
        launch { localChanges.collect { refresh.trySend(Unit) } }
        refresh.trySend(Unit)
        for (signal in refresh) {
            val result = load(groupId, limit)
            result.onSuccess { items -> shownIds.set(items.mapTo(HashSet()) { it.id }) }
            send(result)
        }
    }

    /** Reads every open [feed] again, for a retry or pull to refresh. */
    fun refresh() {
        localChanges.tryEmit(Unit)
    }

    /** Adds the caller's [kind] reaction to [eventId]. Reacting twice with the same kind is not an error. */
    suspend fun react(eventId: Long, kind: ReactionKind): Result<Unit> = remote
        .run { client, userId ->
            try {
                client.postgrest.from("reactions").insert(ReactionDto(eventId, userId, kind.wire))
            } catch (e: RestException) {
                // The primary key (event, user, kind) already exists: the reaction is there, which is what was asked.
                if (e.statusCode != HTTP_CONFLICT) throw e
            }
            Unit
        }
        .onSuccess { refresh() }

    /** Removes the caller's [kind] reaction from [eventId]. Removing one that is not there is not an error. */
    suspend fun unreact(eventId: Long, kind: ReactionKind): Result<Unit> = remote
        .run { client, userId ->
            client.postgrest.from("reactions").delete {
                filter {
                    eq("event_id", eventId)
                    eq("user_id", userId)
                    eq("kind", kind.wire)
                }
            }
            Unit
        }
        .onSuccess { refresh() }

    /**
     * Sends [templateKey] (a key like `keep_going`, 1 to 40 lowercase letters, digits and underscores, which the
     * app turns into a friendly text) to [toUserId], who must be in [groupId]. Never free text: the server refuses
     * anything but a key. The friend sees it as a local notification.
     */
    suspend fun encourage(groupId: String, toUserId: String, templateKey: String): Result<Unit> =
        remote.run { client, _ ->
            client.postgrest.from("encouragements").insert(EncouragementDto(groupId, toUserId, templateKey))
            Unit
        }

    private suspend fun load(groupId: String, limit: Int): Result<List<FeedItem>> = remote.run { client, userId ->
        client.postgrest.from("feed_events")
            .select(Columns.raw(FEED_COLUMNS)) {
                filter { eq("group_id", groupId) }
                order("id", Order.DESCENDING)
                limit(limit.toLong())
            }
            .decodeList<FeedEventDto>()
            .map { it.toDomain(userId) }
    }

    companion object {
        /** How many events a feed shows when the caller does not say. */
        const val DEFAULT_LIMIT = 50

        private const val HTTP_CONFLICT = 409

        // `reactions` is embedded through the foreign key reactions.event_id -> feed_events.id.
        private const val FEED_COLUMNS = "id,group_id,type,actor_id,payload,created_at,reactions(user_id,kind)"
    }
}
