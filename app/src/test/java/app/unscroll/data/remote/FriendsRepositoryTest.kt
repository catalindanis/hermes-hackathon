package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.data.remote.model.FriendNotice
import app.unscroll.data.remote.model.ReactionKind
import io.ktor.http.HttpStatusCode
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FriendsRepositoryTest {
    private val me = MockSupabase.USER_ID
    private val friend = "99999999-2222-4333-8444-555555555555"
    private val groupId = "aaaaaaaa-0000-4000-8000-000000000001"
    private val newGroupId = "aaaaaaaa-0000-4000-8000-000000000002"

    private val group =
        """{"id":"$groupId","name":"Night Owls","emoji":"🦉","invite_code":"K7M2QX",""" +
            """"created_at":"2026-12-12T10:00:00+00:00"}"""

    /** The `feed_events` owner rows by id. An actor is a JSON literal: a quoted id or `null` (a hidden name). */
    private class Backend(var groups: String, val owners: Map<Long, String> = emptyMap()) {
        val groupReads = AtomicInteger()
        var eventStatus = HttpStatusCode.OK
    }

    private fun repository(backend: Backend, vararg changes: FriendChange): Pair<Remote, FriendsRepository> {
        val remote = Remote { request ->
            when (request.url.encodedPath) {
                "/rest/v1/groups" -> {
                    backend.groupReads.incrementAndGet()
                    json(backend.groups)
                }
                "/rest/v1/feed_events" -> {
                    val id = request.url.parameters["id"].orEmpty().removePrefix("eq.").toLong()
                    val actor = backend.owners[id]
                    val body = if (actor == null) "[]" else """[{"id":$id,"group_id":"$groupId","actor_id":$actor}]"""
                    json(body, backend.eventStatus)
                }
                else -> json("[]")
            }
        }
        val source = FriendChangeSource { flowOf(*changes) }
        return remote to
            FriendsRepository(remote.provider, remote.auth, GroupRepository(remote.provider, remote.auth), source)
    }

    private suspend fun Flow<FriendNotice>.all() = toList()

    @Test
    fun anEncouragementBecomesANoticeWithTheGroupName() = runTest {
        val (_, repository) = repository(Backend("[$group]"), FriendChange.Encouraged(7, groupId, "keep_going"))

        val notices = repository.notices().all()

        assertEquals(
            listOf(FriendNotice.Encouraged(7, FriendNotice.GroupRef(groupId, "Night Owls", "🦉"), "keep_going")),
            notices
        )
    }

    @Test
    fun aFriendsReactionOnMyEventBecomesANotice() = runTest {
        val backend = Backend("[$group]", owners = mapOf(3L to "\"$me\""))
        val (_, repository) = repository(backend, FriendChange.Reacted(3, friend, ReactionKind.FIRE))

        val notices = repository.notices().all()

        assertEquals(
            listOf(FriendNotice.Reacted(3, FriendNotice.GroupRef(groupId, "Night Owls", "🦉"), ReactionKind.FIRE)),
            notices
        )
    }

    @Test
    fun reactionsThatAreNotForMeAreDropped() = runTest {
        val backend = Backend("[$group]", owners = mapOf(1L to "\"$friend\"", 2L to "null", 3L to "\"$me\""))
        val (remote, repository) = repository(
            backend,
            FriendChange.Reacted(1, friend, ReactionKind.CLAP), // someone else's event
            FriendChange.Reacted(2, friend, ReactionKind.CLAP), // a hidden name: can't be told apart
            FriendChange.Reacted(3, me, ReactionKind.CLAP), // my own reaction on my event
            FriendChange.Reacted(4, friend, ReactionKind.CLAP) // an event I can't read
        )

        assertTrue(repository.notices().all().isEmpty())
        // My own reaction needs no lookup.
        assertEquals(3, remote.backend.callsTo("/feed_events").size)
    }

    @Test
    fun aFailedLookupDropsOnlyThatNotice() = runTest {
        val backend = Backend("[$group]", owners = mapOf(3L to "\"$me\"")).apply {
            eventStatus = HttpStatusCode.InternalServerError
        }
        val (_, repository) = repository(
            backend,
            FriendChange.Reacted(3, friend, ReactionKind.CLAP),
            FriendChange.Encouraged(8, groupId, "proud_of_you")
        )

        assertEquals(listOf(8L), repository.notices().all().map { (it as FriendNotice.Encouraged).id })
    }

    @Test
    fun groupsAreReadOnceAndAgainForAnUnknownGroup() = runTest {
        val backend = Backend("[$group]")
        val (_, repository) = repository(
            backend,
            FriendChange.Encouraged(1, groupId, "keep_going"),
            FriendChange.Encouraged(2, groupId, "keep_going"),
            FriendChange.Encouraged(3, newGroupId, "keep_going")
        )

        val notices = repository.notices().all()

        assertEquals(2, backend.groupReads.get())
        assertEquals(FriendNotice.GroupRef(newGroupId, null, null), notices.last().group)
    }

    @Test
    fun failsOfflineWithoutListening() = runTest {
        val offline = SupabaseProvider(url = "", anonKey = "")
        val auth = AuthRepository(offline)
        var listened = false
        val repository = FriendsRepository(offline, auth, GroupRepository(offline, auth)) {
            listened = true
            flowOf()
        }

        val error = runCatching { repository.notices().all() }.exceptionOrNull()

        assertEquals(RemoteError.Kind.OFFLINE, (error as RemoteError).kind)
        assertEquals(false, listened)
    }
}
