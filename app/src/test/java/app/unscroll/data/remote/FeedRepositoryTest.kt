package app.unscroll.data.remote

import app.cash.turbine.test
import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.ReactionKind
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

class FeedRepositoryTest {
    private val groupId = "aaaaaaaa-0000-4000-8000-000000000001"
    private val me = MockSupabase.USER_ID
    private val friend = "99999999-2222-4333-8444-555555555555"

    /** Live changes the test pushes by hand. */
    private class FakeChanges : FeedChangeSource {
        val flow = MutableSharedFlow<FeedChange>(extraBufferCapacity = 16)

        override fun changes(groupId: String): Flow<FeedChange> = flow

        // Real time: runTest's virtual time would skip the timeout, and the feed reads on other threads.
        suspend fun awaitSubscriber() = withContext(Dispatchers.Default) {
            withTimeout(SUBSCRIBE_TIMEOUT_MS) { flow.subscriptionCount.first { it > 0 } }
        }
    }

    /** A `feed_events` row as PostgREST sends it. [actor] is a JSON literal: a quoted id or `null` (a hidden name). */
    private fun event(id: Int, type: String = "goal_met", actor: String = "\"$friend\"", reactions: String = "[]") =
        """{"id":$id,"group_id":"$groupId","type":"$type","actor_id":$actor,
            "payload":{"goalId":"g1","templateId":"no_phone_after_11pm","day":"2026-12-12"},
            "created_at":"2026-12-12T10:0$id:00.5+00:00","reactions":$reactions}"""

    private class Backend(var events: String = "[]", var feedStatus: HttpStatusCode = HttpStatusCode.OK) {
        val reads = AtomicInteger()
    }

    private fun fixture(
        backend: Backend,
        changes: FeedChangeSource = FakeChanges(),
        extra: RestHandler = { respond("", HttpStatusCode.Created) }
    ): Pair<Remote, FeedRepository> {
        val remote = Remote { request ->
            if (request.url.encodedPath == "/rest/v1/feed_events" && request.method == HttpMethod.Get) {
                backend.reads.incrementAndGet()
                json(backend.events, backend.feedStatus)
            } else {
                extra(request)
            }
        }
        return remote to FeedRepository(remote.provider, remote.auth, changes)
    }

    /** Waits (real time) long enough for a read that was wrongly triggered to have happened, then checks none did. */
    private suspend fun app.cash.turbine.ReceiveTurbine<*>.assertNoReadFollows(backend: Backend, readsBefore: Int) {
        withContext(Dispatchers.Default) { delay(SETTLE_MS) }
        expectNoEvents()
        assertEquals(readsBefore, backend.reads.get())
    }

    private suspend fun app.cash.turbine.ReceiveTurbine<Result<List<FeedItem>>>.items() = awaitItem().getOrThrow()

    @Test
    fun theFirstEmissionIsTheNewestEventsWithReactionCountsAndMine() = runTest {
        val reactions =
            """[{"user_id":"$me","kind":"clap"},{"user_id":"$friend","kind":"clap"},
                {"user_id":"$friend","kind":"fire"},{"user_id":"$friend","kind":"party"}]"""
        val backend = Backend("[${event(2, reactions = reactions)},${event(1, "member_joined", actor = "null")}]")
        val (remote, repository) = fixture(backend)

        repository.feed(groupId).test {
            val items = items()

            assertEquals(listOf(2L, 1L), items.map { it.id })
            val first = items[0]
            assertEquals("goal_met", first.type)
            assertEquals(friend, first.actorId)
            assertEquals(Instant.parse("2026-12-12T10:02:00.5Z"), first.createdAt)
            assertEquals(JsonPrimitive("no_phone_after_11pm"), first.payload["templateId"])
            // "party" is a kind this version does not know: it is left out, not an error.
            assertEquals(mapOf(ReactionKind.CLAP to 2, ReactionKind.FIRE to 1), first.reactions.counts)
            assertEquals(setOf(ReactionKind.CLAP), first.reactions.mine)
            assertEquals(2, first.reactions.count(ReactionKind.CLAP))
            assertEquals(0, first.reactions.count(ReactionKind.STRONG))
            assertEquals(null, items[1].actorId)
            cancelAndIgnoreRemainingEvents()
        }
        val call = remote.backend.restCalls().first { it.path == "/rest/v1/feed_events" }
        assertTrue(call.query.contains("group_id=eq.$groupId"), "query=${call.query}")
        assertTrue(call.query.contains("order=id.desc"), "query=${call.query}")
        assertTrue(call.query.contains("limit=${FeedRepository.DEFAULT_LIMIT}"), "query=${call.query}")
        assertTrue(call.query.contains("reactions%28user_id%2Ckind%29"), "query=${call.query}")
    }

    @Test
    fun aNewEventOrAReconnectReadsTheFeedAgain() = runTest {
        val backend = Backend("[${event(1)}]")
        val changes = FakeChanges()
        val (_, repository) = fixture(backend, changes)

        repository.feed(groupId).test {
            assertEquals(listOf(1L), items().map { it.id })
            changes.awaitSubscriber()

            backend.events = "[${event(2)},${event(1)}]"
            changes.flow.emit(FeedChange.EventAdded)
            assertEquals(listOf(2L, 1L), items().map { it.id })

            backend.events = "[${event(3)},${event(2)},${event(1)}]"
            changes.flow.emit(FeedChange.Connected)
            assertEquals(listOf(3L, 2L, 1L), items().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aReactionOnAnEventOnScreenReadsAgainButOneOnAnotherEventDoesNot() = runTest {
        val backend = Backend("[${event(1)}]")
        val changes = FakeChanges()
        val (_, repository) = fixture(backend, changes)

        repository.feed(groupId).test {
            assertEquals(0, items().single().reactions.count(ReactionKind.FIRE))
            changes.awaitSubscriber()
            val readsBefore = backend.reads.get()

            changes.flow.emit(FeedChange.Reacted(eventId = 404))
            assertNoReadFollows(backend, readsBefore)

            backend.events = "[${event(1, reactions = """[{"user_id":"$friend","kind":"fire"}]""")}]"
            changes.flow.emit(FeedChange.Reacted(eventId = 1))
            assertEquals(1, items().single().reactions.count(ReactionKind.FIRE))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun reactingInsertsTheOwnReactionAndRefreshesTheFeed() = runTest {
        val backend = Backend("[${event(1)}]")
        val changes = FakeChanges()
        val (remote, repository) = fixture(backend, changes)

        repository.feed(groupId).test {
            items()
            changes.awaitSubscriber()
            backend.events = "[${event(1, reactions = """[{"user_id":"$me","kind":"strong"}]""")}]"

            assertEquals(Result.success(Unit), repository.react(1, ReactionKind.STRONG))

            assertEquals(setOf(ReactionKind.STRONG), items().single().reactions.mine)
            cancelAndIgnoreRemainingEvents()
        }
        val call = remote.backend.callsTo("/reactions").single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals(
            JsonObject(
                mapOf(
                    "event_id" to JsonPrimitive(1),
                    "user_id" to JsonPrimitive(me),
                    "kind" to JsonPrimitive("strong")
                )
            ),
            call.bodyJson()
        )
        // A plain insert: reactions have no UPDATE policy, so a merge upsert would be refused.
        assertFalse(call.prefer.orEmpty().contains("resolution="), "prefer=${call.prefer}")
    }

    @Test
    fun reactingTwiceWithTheSameKindIsNotAnError() = runTest {
        val duplicate = """{"code":"23505","message":"duplicate key value violates unique constraint"}"""
        val (_, repository) = fixture(Backend()) { json(duplicate, HttpStatusCode.Conflict) }

        assertEquals(Result.success(Unit), repository.react(1, ReactionKind.CLAP))
    }

    @Test
    fun aRefusedReactionIsAnErrorAndDoesNotRefresh() = runTest {
        val backend = Backend("[${event(1)}]")
        val changes = FakeChanges()
        val (_, repository) = fixture(backend, changes) {
            json("""{"code":"42501","message":"denied"}""", HttpStatusCode.Forbidden)
        }

        repository.feed(groupId).test {
            items()
            changes.awaitSubscriber()
            val readsBefore = backend.reads.get()

            val error = repository.react(1, ReactionKind.CLAP).exceptionOrNull() as RemoteError

            assertEquals(RemoteError.Kind.SERVER, error.kind)
            assertNoReadFollows(backend, readsBefore)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun unreactingDeletesTheOwnReactionOfThatKind() = runTest {
        val (remote, repository) = fixture(Backend()) { respond("", HttpStatusCode.NoContent) }

        assertEquals(Result.success(Unit), repository.unreact(7, ReactionKind.FIRE))

        val call = remote.backend.callsTo("/reactions").single()
        assertEquals(HttpMethod.Delete, call.method)
        for (part in listOf("event_id=eq.7", "user_id=eq.$me", "kind=eq.fire")) {
            assertTrue(call.query.contains(part), "missing $part in ${call.query}")
        }
    }

    @Test
    fun aFailedFirstReadIsAFailureThatARefreshCanRecoverFrom() = runTest {
        val backend = Backend("""{"code":"XX000","message":"boom"}""", HttpStatusCode.InternalServerError)
        val changes = FakeChanges()
        val (_, repository) = fixture(backend, changes)

        repository.feed(groupId).test {
            val failure = awaitItem().exceptionOrNull() as RemoteError
            assertEquals(RemoteError.Kind.SERVER, failure.kind)
            changes.awaitSubscriber()

            backend.feedStatus = HttpStatusCode.OK
            backend.events = "[${event(1)}]"
            repository.refresh()

            assertEquals(listOf(1L), items().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aBrokenLiveConnectionLeavesTheFeedWorking() = runTest {
        val broken = FeedChangeSource { flow { throw IOException("socket closed") } }
        val backend = Backend("[${event(1)}]")
        val (_, repository) = fixture(backend, broken)

        repository.feed(groupId).test {
            assertEquals(listOf(1L), items().map { it.id })

            backend.events = "[${event(2)},${event(1)}]"
            repository.refresh()

            assertEquals(listOf(2L, 1L), items().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun theLimitIsPassedToTheQuery() = runTest {
        val (remote, repository) = fixture(Backend("[]"))

        repository.feed(groupId, limit = 5).test {
            items()
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(remote.backend.callsTo("/feed_events").first().query.contains("limit=5"))
    }

    @Test
    fun encourageSendsOnlyTheGroupTheFriendAndATemplateKey() = runTest {
        val (remote, repository) = fixture(Backend())

        assertEquals(Result.success(Unit), repository.encourage(groupId, friend, "keep_going"))

        val call = remote.backend.callsTo("/encouragements").single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals(
            JsonObject(
                mapOf(
                    "group_id" to JsonPrimitive(groupId),
                    "to_user" to JsonPrimitive(friend),
                    "template_key" to JsonPrimitive("keep_going")
                )
            ),
            call.bodyJson()
        )
    }

    @Test
    fun encouragingSomeoneOutsideTheGroupIsAServerError() = runTest {
        val denied = """{"code":"42501","message":"new row violates row-level security policy"}"""
        val (_, repository) = fixture(Backend()) { json(denied, HttpStatusCode.Forbidden) }

        val error = repository.encourage(groupId, friend, "keep_going").exceptionOrNull() as RemoteError

        assertEquals(RemoteError.Kind.SERVER, error.kind)
    }

    @Test
    fun offlineFeedReportsItAndWritesFail() = runTest {
        val provider = SupabaseProvider(url = "", anonKey = "")
        val repository = FeedRepository(provider, AuthRepository(provider))

        repository.feed(groupId).test {
            assertEquals(RemoteError.Kind.OFFLINE, (awaitItem().exceptionOrNull() as RemoteError).kind)
            cancelAndIgnoreRemainingEvents()
        }
        val writes = listOf(
            repository.react(1, ReactionKind.CLAP),
            repository.unreact(1, ReactionKind.CLAP),
            repository.encourage(groupId, friend, "keep_going")
        )
        for (result in writes) assertEquals(RemoteError.Kind.OFFLINE, (result.exceptionOrNull() as RemoteError).kind)
    }

    private companion object {
        const val SUBSCRIBE_TIMEOUT_MS = 5_000L
        const val SETTLE_MS = 300L
    }
}
