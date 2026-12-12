package app.unscroll.data.remote

import app.unscroll.R
import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.data.remote.model.AccessInfo
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.data.remote.model.ReferralSummary
import app.unscroll.engine.time.FakeClock
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

class PlusRepositoryTest {
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val until = Instant.parse("2026-12-19T10:00:00.123456Z")
    private val untilJson = "2026-12-19T10:00:00.123456+00:00"

    // The phone keeps the end date as epoch milliseconds.
    private val untilCached = Instant.ofEpochMilli(until.toEpochMilli())
    private val store = InMemoryDataStore()
    private val settings = SettingsStore(store, emptySet())

    private fun repository(remote: Remote, at: Instant = now) =
        SupabasePlusRepository(remote.provider, remote.auth, FakeClock(at), settings)

    private fun errorOf(result: Result<*>) = result.exceptionOrNull() as RemoteError

    private fun accessRow(
        plusUntil: String? = untilJson,
        source: String? = "demo",
        invited: Int = 0,
        qualified: Int = 0,
        bonusDays: Int = 0
    ): String {
        val until = if (plusUntil == null) "null" else "\"$plusUntil\""
        val src = if (source == null) "null" else "\"$source\""
        return """[{"plus_until":$until,"source":$src,"invited":$invited,""" +
            """"qualified":$qualified,"bonus_days":$bonusDays}]"""
    }

    private suspend fun cached() = settings.settings.first()

    @Test
    fun theStatusIsFreeBeforeTheFirstRefresh() = runTest {
        val repository = repository(Remote { json("[]") })

        assertEquals(PlusStatus.FREE, repository.status.value)
        assertEquals(PlusStatus(active = false, until = null, source = null), PlusStatus.FREE)
    }

    @Test
    fun refreshForAPersonWithNothingIsFreeWithNoReferrals() = runTest {
        val remote = Remote { json(accessRow(plusUntil = null, source = null)) }
        val repository = repository(remote)

        assertEquals(
            Result.success(AccessInfo(PlusStatus.FREE, ReferralSummary.NONE)),
            repository.refresh()
        )

        val call = remote.backend.restCalls().single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals("/rest/v1/rpc/my_access", call.path)
        assertNull(cached().plusUntil)
        assertEquals(0, cached().bonusDays)
    }

    @Test
    fun anEmptyAnswerIsTreatedAsNothing() = runTest {
        val repository = repository(Remote { json("[]") })

        assertEquals(AccessInfo(PlusStatus.FREE, ReferralSummary.NONE), repository.refresh().getOrThrow())
    }

    @Test
    fun refreshMapsTheRowPublishesItAndWritesTheCache() = runTest {
        val remote = Remote { json(accessRow(source = "demo", invited = 3, qualified = 2, bonusDays = 14)) }
        val repository = repository(remote)

        val info = repository.refresh().getOrThrow()

        assertEquals(PlusStatus(active = true, until = until, source = PlusSource.DEMO), info.plus)
        assertEquals(ReferralSummary(invited = 3, qualified = 2, bonusDays = 14), info.referrals)
        assertEquals(info.plus, repository.status.value)
        assertEquals(untilCached, cached().plusUntil)
        assertEquals(14, cached().bonusDays)
    }

    @Test
    fun anOldGiftRowIsStillPlus() = runTest {
        val remote = Remote { json(accessRow(source = "gift")) }

        val info = repository(remote).refresh().getOrThrow()

        assertEquals(PlusStatus(active = true, until = until, source = PlusSource.GIFT), info.plus)
    }

    @Test
    fun anEndDateInThePastIsNotActiveButIsCached() = runTest {
        val remote = Remote { json(accessRow()) }
        val repository = repository(remote, at = Instant.parse("2026-12-20T00:00:00Z"))

        val info = repository.refresh().getOrThrow()

        assertEquals(PlusStatus(active = false, until = until, source = PlusSource.DEMO), info.plus)
        assertEquals(untilCached, cached().plusUntil)
    }

    @Test
    fun aSourceTheAppDoesNotKnowKeepsTheDates() = runTest {
        val remote = Remote { json(accessRow(source = "purchase")) }

        val status = repository(remote).refresh().getOrThrow().plus

        assertTrue(status.active)
        assertEquals(until, status.until)
        assertNull(status.source)
    }

    @Test
    fun aFailedRefreshKeepsTheLastStatusAndTheCache() = runTest {
        var failing = false
        val remote = Remote {
            if (failing) rpcError("not_authenticated") else json(accessRow(bonusDays = 7))
        }
        val repository = repository(remote)
        val known = repository.refresh().getOrThrow()
        val writes = store.writes

        failing = true
        val result = repository.refresh()

        assertEquals(RemoteError.Kind.AUTH, errorOf(result).kind)
        assertEquals(known.plus, repository.status.value)
        assertEquals(writes, store.writes)
        assertEquals(untilCached, cached().plusUntil)
        assertEquals(7, cached().bonusDays)
    }

    @Test
    fun aCacheWriteThatFailsDoesNotFailTheCall() = runTest {
        store.failWrites = true
        val repository = repository(Remote { json(accessRow()) })

        val info = repository.refresh().getOrThrow()

        assertTrue(info.plus.active)
        assertEquals(info.plus, repository.status.value)
    }

    @Test
    fun demoSubscribeSendsThePlanIdAndPublishesADemoStatus() = runTest {
        val remote = Remote { json("\"$untilJson\"") }
        val repository = repository(remote)

        val status = repository.demoSubscribe(PlusPlan.YEARLY).getOrThrow()

        assertEquals(PlusStatus(active = true, until = until, source = PlusSource.DEMO), status)
        assertEquals(status, repository.status.value)
        assertEquals(untilCached, cached().plusUntil)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/demo_subscribe", call.path)
        assertEquals(JsonObject(mapOf("plan_id" to JsonPrimitive("yearly"))), call.bodyJson())
    }

    @Test
    fun everyPlanIsSentWithTheServersName() = runTest {
        val remote = Remote { json("\"$untilJson\"") }
        val repository = repository(remote)

        for (plan in PlusPlan.entries) repository.demoSubscribe(plan).getOrThrow()

        assertEquals(
            listOf("monthly", "yearly", "organisation"),
            remote.backend.restCalls().map { (it.bodyJson()["plan_id"] as JsonPrimitive).content }
        )
    }

    @Test
    fun demoSubscribeWithAPlanTheServerRefusesIsAFriendlyErrorAndWritesNothing() = runTest {
        val remote = Remote { rpcError("invalid_plan") }
        val repository = repository(remote)

        val error = errorOf(repository.demoSubscribe(PlusPlan.MONTHLY))

        assertEquals(RemoteError.Kind.INVALID_PLUS, error.kind)
        assertEquals(R.string.error_remote_invalid_plus, error.messageRes)
        assertEquals(PlusStatus.FREE, repository.status.value)
        assertEquals(0, store.writes)
    }

    @Test
    fun myReferralCodeReadsTheCode() = runTest {
        val remote = Remote { json("\"K7M2QX\"") }

        assertEquals("K7M2QX", repository(remote).myReferralCode().getOrThrow())

        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/my_referral_code", call.path)
        assertEquals(0, store.writes)
    }

    @Test
    fun useReferralCodeSendsTheCodeAsTypedAndSavesThatItWasUsed() = runTest {
        val remote = Remote { respond("", HttpStatusCode.NoContent) }

        assertEquals(Result.success(Unit), repository(remote).useReferralCode(" k7m 2qx\n"))

        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/use_referral_code", call.path)
        assertEquals(JsonObject(mapOf("code" to JsonPrimitive(" k7m 2qx\n"))), call.bodyJson())
        assertTrue(cached().inviteCodeUsed)
    }

    @Test
    fun useReferralCodeMapsEachRefusalToItsFriendlyMessage() = runTest {
        val expected = mapOf(
            "own_code" to (RemoteError.Kind.OWN_CODE to R.string.error_remote_own_code),
            "already_invited" to (RemoteError.Kind.ALREADY_INVITED to R.string.error_remote_already_invited),
            // The group flow's invite message must not show for a referral.
            "invalid_code" to (RemoteError.Kind.INVITE_NOT_FOUND to R.string.error_remote_invite_not_found),
            "not_authenticated" to (RemoteError.Kind.AUTH to R.string.error_remote_auth)
        )

        for ((code, kindAndMessage) in expected) {
            val repository = repository(Remote { rpcError(code) })

            val error = errorOf(repository.useReferralCode("K7M2QX"))

            assertEquals(kindAndMessage.first, error.kind, code)
            assertEquals(kindAndMessage.second, error.messageRes, code)
        }
    }

    @Test
    fun aCodeThatIsRefusedIsNotSavedAsUsedExceptWhenTheServerAlreadyHasAnInviter() = runTest {
        for (code in listOf("own_code", "invalid_code", "not_authenticated")) {
            repository(Remote { rpcError(code) }).useReferralCode("K7M2QX")
            assertFalse(cached().inviteCodeUsed, code)
        }

        repository(Remote { rpcError("already_invited") }).useReferralCode("K7M2QX")

        assertTrue(cached().inviteCodeUsed)
    }

    @Test
    fun reportQualifiedCallsTheRpcWithNoArgumentsAndSavesIt() = runTest {
        val remote = Remote { respond("", HttpStatusCode.NoContent) }

        assertEquals(Result.success(Unit), repository(remote).reportQualified())

        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/report_referral_qualified", call.path)
        assertTrue(cached().qualificationReported)
    }

    @Test
    fun aFailedReportIsNotSavedSoTheNextRunRetries() = runTest {
        var failing = true
        val remote = Remote { if (failing) rpcError("not_authenticated") else respond("", HttpStatusCode.NoContent) }
        val repository = repository(remote)

        assertEquals(RemoteError.Kind.AUTH, errorOf(repository.reportQualified()).kind)
        assertFalse(cached().qualificationReported)

        failing = false
        assertEquals(Result.success(Unit), repository.reportQualified())
        assertTrue(cached().qualificationReported)
    }

    @Test
    fun withoutSupabaseEveryCallIsOfflineAndNothingIsWritten() = runTest {
        val provider = SupabaseProvider(url = "", anonKey = "")
        val repository = SupabasePlusRepository(provider, AuthRepository(provider), FakeClock(now), settings)

        val results = listOf(
            repository.refresh(),
            repository.demoSubscribe(PlusPlan.MONTHLY),
            repository.myReferralCode(),
            repository.useReferralCode("K7M2QX"),
            repository.reportQualified()
        )

        for (result in results) assertEquals(RemoteError.Kind.OFFLINE, errorOf(result).kind)
        assertEquals(PlusStatus.FREE, repository.status.value)
        assertEquals(0, store.writes)
    }
}
