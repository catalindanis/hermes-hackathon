package app.unscroll.data.remote

import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.model.AccessInfo
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.data.remote.model.ReferralSummary
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The fake must follow the server's rules, or the screens built on it would pass tests the real thing fails. */
class FakePlusRepositoryTest {
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val clock = FakeClock(now)
    private val server = FakePlusServer()
    private val anaSettings = SettingsStore(InMemoryDataStore(), emptySet())
    private val ana = FakePlusRepository(clock, userId = "ana", server = server, settings = anaSettings)
    private val bogdan = FakePlusRepository(clock, userId = "bogdan", server = server)
    private val cristi = FakePlusRepository(clock, userId = "cristi", server = server)

    private fun days(n: Long) = now.plus(Duration.ofDays(n))

    private fun kindOf(result: Result<*>) = (result.exceptionOrNull() as RemoteError).kind

    private suspend fun cached() = anaSettings.settings.first()

    @Test
    fun aNewPersonIsFreeWithNoReferrals() = runTest {
        assertEquals(PlusStatus.FREE, ana.status.value)
        assertEquals(AccessInfo(PlusStatus.FREE, ReferralSummary.NONE), ana.refresh().getOrThrow())
    }

    @Test
    fun theCodeIsTheSameEveryTimeAndDiffersBetweenPeople() = runTest {
        val first = ana.myReferralCode().getOrThrow()

        assertEquals(first, ana.myReferralCode().getOrThrow())
        assertTrue(first != bogdan.myReferralCode().getOrThrow())
    }

    @Test
    fun aFriendUsesTheCodeOnceAndTheInviterSeesOnlyCounts() = runTest {
        val code = ana.myReferralCode().getOrThrow()

        assertEquals(Result.success(Unit), bogdan.useReferralCode(" ${code.lowercase()} \n"))
        assertEquals(Result.success(Unit), cristi.useReferralCode(code))

        assertEquals(ReferralSummary(invited = 2, qualified = 0, bonusDays = 0), ana.refresh().getOrThrow().referrals)
    }

    @Test
    fun yourOwnCodeAnUnknownCodeAndASecondCodeAreRefused() = runTest {
        val anasCode = ana.myReferralCode().getOrThrow()
        val bogdansCode = bogdan.myReferralCode().getOrThrow()

        assertEquals(RemoteError.Kind.OWN_CODE, kindOf(ana.useReferralCode(anasCode)))
        assertEquals(RemoteError.Kind.INVITE_NOT_FOUND, kindOf(ana.useReferralCode("000000")))

        bogdan.useReferralCode(anasCode).getOrThrow()
        assertEquals(RemoteError.Kind.ALREADY_INVITED, kindOf(bogdan.useReferralCode(anasCode)))
        assertEquals(RemoteError.Kind.ALREADY_INVITED, kindOf(bogdan.useReferralCode(bogdansCode)))
        // Checked first, whatever the second code is.
        assertEquals(RemoteError.Kind.ALREADY_INVITED, kindOf(bogdan.useReferralCode("000000")))
    }

    @Test
    fun aReportCountsOnceAndKeepsTheDaysItWasWorth() = runTest {
        val code = ana.myReferralCode().getOrThrow()
        bogdan.useReferralCode(code).getOrThrow()
        cristi.useReferralCode(code).getOrThrow()

        bogdan.reportQualified().getOrThrow()
        server.bonusDays = 3
        bogdan.reportQualified().getOrThrow()
        cristi.reportQualified().getOrThrow()
        server.bonusDays = 7

        assertEquals(ReferralSummary(invited = 2, qualified = 2, bonusDays = 10), ana.refresh().getOrThrow().referrals)
    }

    @Test
    fun aReportFromSomeoneNobodyInvitedDoesNothing() = runTest {
        assertEquals(Result.success(Unit), ana.reportQualified())

        assertEquals(ReferralSummary.NONE, ana.refresh().getOrThrow().referrals)
    }

    @Test
    fun aSubscriptionExtendsFromTheLaterOfNowAndTheCurrentEndDate() = runTest {
        assertEquals(PlusStatus(true, days(30), PlusSource.DEMO), ana.demoSubscribe(PlusPlan.MONTHLY).getOrThrow())
        assertEquals(PlusStatus(true, days(395), PlusSource.DEMO), ana.demoSubscribe(PlusPlan.YEARLY).getOrThrow())
        assertEquals(
            PlusStatus(true, days(365), PlusSource.DEMO),
            bogdan.demoSubscribe(PlusPlan.ORGANISATION).getOrThrow()
        )
    }

    @Test
    fun anExpiredPlusRestartsFromNow() = runTest {
        server.entitlements["bogdan"] = FakePlusServer.Entitlement(days(-10), PlusSource.GIFT)
        assertEquals(
            PlusStatus(active = false, until = days(-10), source = PlusSource.GIFT),
            bogdan.refresh().getOrThrow().plus
        )

        val status = bogdan.demoSubscribe(PlusPlan.MONTHLY).getOrThrow()

        assertEquals(PlusStatus(active = true, until = days(30), source = PlusSource.DEMO), status)
    }

    @Test
    fun theDaysFollowTheConfig() = runTest {
        server.yearlyDays = 400

        assertEquals(days(400), ana.demoSubscribe(PlusPlan.YEARLY).getOrThrow().until)
    }

    @Test
    fun successfulCallsWriteThePhonesCache() = runTest {
        val code = bogdan.myReferralCode().getOrThrow()
        cristi.useReferralCode(code).getOrThrow()
        cristi.reportQualified().getOrThrow()

        ana.useReferralCode(code).getOrThrow()
        assertTrue(cached().inviteCodeUsed)
        ana.reportQualified().getOrThrow()
        assertTrue(cached().qualificationReported)

        ana.demoSubscribe(PlusPlan.MONTHLY).getOrThrow()
        assertEquals(days(30), cached().plusUntil)

        bogdan.reportQualified().getOrThrow() // not invited: nothing
        val anasCode = ana.myReferralCode().getOrThrow()
        bogdan.useReferralCode(anasCode).getOrThrow()
        bogdan.reportQualified().getOrThrow()
        ana.refresh().getOrThrow()
        assertEquals(7, cached().bonusDays)
    }

    @Test
    fun aRefusedCodeIsNotCachedExceptWhenTheServerAlreadyHasAnInviter() = runTest {
        ana.useReferralCode("000000")
        assertFalse(cached().inviteCodeUsed)

        val code = bogdan.myReferralCode().getOrThrow()
        server.referrals["ana"] = FakePlusServer.Referral("cristi")
        ana.useReferralCode(code)

        assertTrue(cached().inviteCodeUsed)
    }

    @Test
    fun offlineFailsEveryCallAndKeepsTheStatusAndTheCache() = runTest {
        ana.demoSubscribe(PlusPlan.MONTHLY).getOrThrow()
        val known = ana.status.value
        val cachedUntil = cached().plusUntil
        ana.offline = true

        val results = listOf(
            ana.refresh(),
            ana.demoSubscribe(PlusPlan.YEARLY),
            ana.myReferralCode(),
            ana.useReferralCode("FAKE01"),
            ana.reportQualified()
        )

        for (result in results) assertEquals(RemoteError.Kind.OFFLINE, kindOf(result))
        assertEquals(known, ana.status.value)
        assertEquals(cachedUntil, cached().plusUntil)
        assertFalse(cached().inviteCodeUsed)
        assertFalse(cached().qualificationReported)
        assertNull(server.referrals["ana"])
    }
}
