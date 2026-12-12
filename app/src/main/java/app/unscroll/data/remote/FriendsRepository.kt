package app.unscroll.data.remote

import app.unscroll.data.remote.dto.FeedEventOwnerDto
import app.unscroll.data.remote.model.FriendNotice
import app.unscroll.data.remote.model.Group
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * What friends did for the signed-in user, for local notifications: an Encourage addressed to them, and a reaction
 * by someone else on one of their own feed events. A reaction on an event with a hidden name (null actor) can't be
 * told apart from anyone else's, so it is not reported.
 */
class FriendsRepository(
    private val provider: SupabaseProvider,
    private val auth: AuthRepository,
    private val groups: GroupRepository,
    private val changes: FriendChangeSource = RealtimeFriendChangeSource(provider)
) {
    private val remote = RemoteSession(provider, auth)

    /**
     * Notices while one live connection lasts. Fails when signing in fails (offline, unconfigured) or the connection
     * can't join, and ends when it was lost, so the caller decides when to listen again. A lookup that fails drops
     * that one notice, never the stream.
     */
    fun notices(): Flow<FriendNotice> = flow {
        // The socket must join as the signed-in user (the anon role can read nothing), so sign in first.
        val me = auth.ensureSignedIn().getOrThrow()
        val names = GroupNames(groups)
        changes.changes(me).collect { change ->
            val notice = when (change) {
                is FriendChange.Encouraged ->
                    FriendNotice.Encouraged(change.id, names.find(change.groupId), change.templateKey)
                is FriendChange.Reacted -> {
                    if (change.userId == me) return@collect
                    val owner = eventOwner(change.eventId) ?: return@collect
                    if (owner.actorId != me) return@collect
                    FriendNotice.Reacted(change.eventId, names.find(owner.groupId), change.kind)
                }
            }
            emit(notice)
        }
    }

    private suspend fun eventOwner(eventId: Long): FeedEventOwnerDto? = remote.run { client, _ ->
        client.postgrest.from("feed_events")
            .select(Columns.list("id", "group_id", "actor_id")) { filter { eq("id", eventId) } }
            .decodeList<FeedEventOwnerDto>()
            .firstOrNull()
    }.getOrNull()

    /** The caller's groups, read once per connection and again for a group it does not know yet (just joined). */
    private class GroupNames(private val groups: GroupRepository) {
        private var known: Map<String, Group>? = null

        suspend fun find(groupId: String): FriendNotice.GroupRef {
            val cached = known
            val group = cached?.get(groupId) ?: run {
                val fresh = groups.myGroups().getOrNull()?.associateBy { it.id }
                if (fresh != null) known = fresh
                (fresh ?: cached)?.get(groupId)
            }
            return FriendNotice.GroupRef(groupId, group?.name, group?.emoji)
        }
    }
}
