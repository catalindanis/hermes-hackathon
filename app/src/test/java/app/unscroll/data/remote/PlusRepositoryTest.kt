package app.unscroll.data.remote

import app.unscroll.R
import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.data.remote.model.GiftCode
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.engine.mandarin.GiftKind
import app.unscroll.engine.time.FakeClock
import io.ktor.http.HttpMethod
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

class PlusRepositoryTest {
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val until = Instant.parse("2026-12-19T10:00:00.123456Z")
    private val untilJson = "2026-12-19T10:00:00.123456+00:00"

    private fun repository(remote: Remote, at: Instant = now) =
        SupabasePlusRepository(remote.provider, remote.auth, FakeClock(at))

    private fun errorOf(result: Result<*>) = result.exceptionOrNull() as RemoteError

    @Test
    fun theStatusIsFreeBeforeTheFirstRefresh() = runTest {
        val repository = repository(Remote { json("[]") })

        assertEquals(PlusStatus.FREE, repository.status.value)
        assertEquals(PlusStatus(active = false, until = null, source = null), PlusStatus.FREE)
    }

    @Test
    fun refreshWithoutARowIsFree() = runTest {
        val remote = Remote { json("[]") }
        val repository = repository(remote)

        assertEquals(Result.success(PlusStatus.FREE), repository.refresh())

        val call = remote.backend.restCalls().single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals("/rest/v1/rpc/my_plus", call.path)
    }

    @Test
    fun refreshMapsTheRowAndPublishesIt() = runTest {
        val remote = Remote { json("""[{"plus_until":"$untilJson","source":"gift"}]""") }
        val repository = repository(remote)

        val status = repository.refresh().getOrThrow()

        assertEquals(PlusStatus(active = true, until = until, source = PlusSource.GIFT), status)
        assertEquals(status, repository.status.value)
    }

    @Test
    fun anEndDateInThePastIsNotActive() = runTest {
        val remote = Remote { json("""[{"plus_until":"$untilJson","source":"demo"}]""") }
        val repository = repository(remote, at = Instant.parse("2026-12-20T00:00:00Z"))

        val status = repository.refresh().getOrThrow()

        assertEquals(PlusStatus(active = false, until = until, source = PlusSource.DEMO), status)
    }

    @Test
    fun aSourceTheAppDoesNotKnowKeepsTheDates() = runTest {
        val remote = Remote { json("""[{"plus_until":"$untilJson","source":"purchase"}]""") }

        val status = repository(remote).refresh().getOrThrow()

        assertTrue(status.active)
        assertEquals(until, status.until)
        assertNull(status.source)
    }

    @Test
    fun aFailedRefreshKeepsTheLastStatus() = runTest {
        var failing = false
        val remote = Remote {
            if (failing) rpcError("not_authenticated") else json("""[{"plus_until":"$untilJson","source":"gift"}]""")
        }
        val repository = repository(remote)
        val known = repository.refresh().getOrThrow()

        failing = true
        val result = repository.refresh()

        assertEquals(RemoteError.Kind.AUTH, errorOf(result).kind)
        assertEquals(known, repository.status.value)
    }

    @Test
    fun demoSubscribeSendsThePlanAndPublishesADemoStatus() = runTest {
        val remote = Remote { json("\"$untilJson\"") }
        val repository = repository(remote)

        val status = repository.demoSubscribe("plus").getOrThrow()

        assertEquals(PlusStatus(active = true, until = until, source = PlusSource.DEMO), status)
        assertEquals(status, repository.status.value)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/demo_subscribe", call.path)
        assertEquals(JsonObject(mapOf("plan_id" to JsonPrimitive("plus"))), call.bodyJson())
    }

    @Test
    fun demoSubscribeWithAnUnknownPlanIsAFriendlyError() = runTest {
        val remote = Remote { rpcError("invalid_plan") }
        val repository = repository(remote)

        val error = errorOf(repository.demoSubscribe("gold"))

        assertEquals(RemoteError.Kind.INVALID_PLUS, error.kind)
        assertEquals(R.string.error_remote_invalid_plus, error.messageRes)
        assertEquals(PlusStatus.FREE, repository.status.value)
    }

    @Test
    fun createGiftSendsTheLowercaseKindAndReadsWhetherItWasUsed() = runTest {
        val remote = Remote { request ->
            when {
                request.url.encodedPath.endsWith("/rpc/create_gift_code") ->
                    json("""{"code":"K7M2QX","kind":"month","days":30}""")
                else -> json("""[{"code":"K7M2QX","kind":"month","days":30,"redeemed":true}]""")
            }
        }

        val gift = repository(remote).createGift(GiftKind.MONTH).getOrThrow()

        assertEquals(GiftCode("K7M2QX", GiftKind.MONTH, 30, redeemed = true), gift)
        val calls = remote.backend.restCalls()
        assertEquals(listOf("/rest/v1/rpc/create_gift_code", "/rest/v1/rpc/my_gift_codes"), calls.map { it.path })
        assertEquals(JsonObject(mapOf("kind" to JsonPrimitive("month"))), calls.first().bodyJson())
    }

    @Test
    fun createGiftFallsBackToTheCreatedCodeWhenTheListLacksIt() = runTest {
        val remote = Remote { request ->
            if (request.url.encodedPath.endsWith("/rpc/create_gift_code")) {
                json("""{"code":"K7M2QX","kind":"week","days":7}""")
            } else {
                json("[]")
            }
        }

        val gift = repository(remote).createGift(GiftKind.WEEK).getOrThrow()

        assertEquals(GiftCode("K7M2QX", GiftKind.WEEK, 7, redeemed = false), gift)
    }

    @Test
    fun createGiftMapsInvalidKind() = runTest {
        val remote = Remote { rpcError("invalid_kind") }

        assertEquals(RemoteError.Kind.INVALID_PLUS, errorOf(repository(remote).createGift(GiftKind.WEEK)).kind)
    }

    @Test
    fun redeemGiftSendsTheCodeAsTypedAndPublishesAGiftStatus() = runTest {
        val remote = Remote { json("\"$untilJson\"") }
        val repository = repository(remote)

        val status = repository.redeemGift(" k7m 2qx\n").getOrThrow()

        assertEquals(PlusStatus(active = true, until = until, source = PlusSource.GIFT), status)
        assertEquals(status, repository.status.value)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/redeem_gift_code", call.path)
        assertEquals(JsonObject(mapOf("code" to JsonPrimitive(" k7m 2qx\n"))), call.bodyJson())
    }

    @Test
    fun redeemGiftMapsEachRefusalToItsFriendlyMessage() = runTest {
        val expected = mapOf(
            "own_code" to (RemoteError.Kind.OWN_CODE to R.string.error_remote_own_code),
            "already_redeemed" to (RemoteError.Kind.ALREADY_REDEEMED to R.string.error_remote_already_redeemed),
            // The group flow's invite message must not show for a gift.
            "invalid_code" to (RemoteError.Kind.GIFT_NOT_FOUND to R.string.error_remote_gift_not_found)
        )

        for ((code, kindAndMessage) in expected) {
            val repository = repository(Remote { rpcError(code) })

            val error = errorOf(repository.redeemGift("K7M2QX"))

            assertEquals(kindAndMessage.first, error.kind, code)
            assertEquals(kindAndMessage.second, error.messageRes, code)
            assertEquals(PlusStatus.FREE, repository.status.value, code)
        }
    }

    @Test
    fun myGiftsMapsTheListAndSkipsAKindTheAppDoesNotKnow() = runTest {
        val remote = Remote {
            json(
                """[{"code":"AAAAAA","kind":"week","days":7,"redeemed":false},""" +
                    """{"code":"BBBBBB","kind":"year","days":365,"redeemed":false},""" +
                    """{"code":"CCCCCC","kind":"month","days":30,"redeemed":true}]"""
            )
        }

        val gifts = repository(remote).myGifts().getOrThrow()

        assertEquals(
            listOf(
                GiftCode("AAAAAA", GiftKind.WEEK, 7, redeemed = false),
                GiftCode("CCCCCC", GiftKind.MONTH, 30, redeemed = true)
            ),
            gifts
        )
        assertEquals("/rest/v1/rpc/my_gift_codes", remote.backend.restCalls().single().path)
    }

    @Test
    fun withoutSupabaseEveryCallIsOfflineAndTheStatusStaysFree() = runTest {
        val provider = SupabaseProvider(url = "", anonKey = "")
        val repository = SupabasePlusRepository(provider, AuthRepository(provider), FakeClock(now))

        val results = listOf(
            repository.refresh(),
            repository.demoSubscribe("plus"),
            repository.createGift(GiftKind.WEEK),
            repository.redeemGift("K7M2QX"),
            repository.myGifts()
        )

        for (result in results) assertEquals(RemoteError.Kind.OFFLINE, errorOf(result).kind)
        assertEquals(PlusStatus.FREE, repository.status.value)
    }
}
