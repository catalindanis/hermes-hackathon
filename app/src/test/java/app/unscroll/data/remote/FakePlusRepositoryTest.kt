package app.unscroll.data.remote

import app.unscroll.data.remote.model.GiftCode
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.engine.mandarin.GiftKind
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The fake must follow the server's rules, or the screens built on it would pass tests the real thing fails. */
class FakePlusRepositoryTest {
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val clock = FakeClock(now)
    private val server = FakePlusServer()
    private val ana = FakePlusRepository(clock, userId = "ana", server = server)
    private val bogdan = FakePlusRepository(clock, userId = "bogdan", server = server)

    private fun days(n: Long) = now.plus(Duration.ofDays(n))

    private fun kindOf(result: Result<*>) = (result.exceptionOrNull() as RemoteError).kind

    @Test
    fun aNewPersonIsFree() = runTest {
        assertEquals(PlusStatus.FREE, ana.status.value)
        assertEquals(PlusStatus.FREE, ana.refresh().getOrThrow())
    }

    @Test
    fun aCodeWorksOnceAndTheSecondCallReturnsTheSameCode() = runTest {
        val first = ana.createGift(GiftKind.WEEK).getOrThrow()
        val again = ana.createGift(GiftKind.WEEK).getOrThrow()
        val month = ana.createGift(GiftKind.MONTH).getOrThrow()

        assertEquals(first, again)
        assertEquals(7, first.days)
        assertEquals(30, month.days)
        assertTrue(first.code != month.code)

        val status = bogdan.redeemGift(" ${first.code.lowercase()} \n").getOrThrow()

        assertEquals(PlusStatus(active = true, until = days(7), source = PlusSource.GIFT), status)
        assertEquals(status, bogdan.status.value)
        assertEquals(RemoteError.Kind.ALREADY_REDEEMED, kindOf(bogdan.redeemGift(first.code)))
        assertEquals(
            listOf(first.copy(redeemed = true), month),
            ana.myGifts().getOrThrow()
        )
    }

    @Test
    fun yourOwnCodeAndAnUnknownCodeAreRefused() = runTest {
        val gift = ana.createGift(GiftKind.WEEK).getOrThrow()

        assertEquals(RemoteError.Kind.OWN_CODE, kindOf(ana.redeemGift(gift.code)))
        assertEquals(RemoteError.Kind.GIFT_NOT_FOUND, kindOf(ana.redeemGift("000000")))
        assertEquals(PlusStatus.FREE, ana.status.value)
    }

    @Test
    fun aRedeemExtendsFromTheLaterOfNowAndTheCurrentEndDate() = runTest {
        bogdan.demoSubscribe("organisation").getOrThrow() // 30 days
        val gift = ana.createGift(GiftKind.WEEK).getOrThrow()

        val status = bogdan.redeemGift(gift.code).getOrThrow()

        assertEquals(PlusStatus(active = true, until = days(37), source = PlusSource.GIFT), status)
    }

    @Test
    fun anExpiredPlusRestartsFromNow() = runTest {
        server.entitlements["bogdan"] = FakePlusServer.Entitlement(days(-10), PlusSource.DEMO)
        assertEquals(
            PlusStatus(active = false, until = days(-10), source = PlusSource.DEMO),
            bogdan.refresh().getOrThrow()
        )

        val status = bogdan.demoSubscribe("plus").getOrThrow()

        assertEquals(PlusStatus(active = true, until = days(30), source = PlusSource.DEMO), status)
    }

    @Test
    fun theDaysFollowTheConfig() = runTest {
        server.weekDays = 3

        val gift = ana.createGift(GiftKind.WEEK).getOrThrow()

        assertEquals(GiftCode(gift.code, GiftKind.WEEK, 3, redeemed = false), ana.myGifts().getOrThrow().single())
    }

    @Test
    fun anUnknownPlanIsRefused() = runTest {
        assertEquals(RemoteError.Kind.INVALID_PLUS, kindOf(ana.demoSubscribe("gold")))
        assertEquals(PlusStatus.FREE, ana.status.value)
    }

    @Test
    fun offlineFailsEveryCallAndKeepsTheStatus() = runTest {
        ana.demoSubscribe("plus").getOrThrow()
        val known = ana.status.value
        ana.offline = true

        val results = listOf(
            ana.refresh(),
            ana.demoSubscribe("plus"),
            ana.createGift(GiftKind.WEEK),
            ana.redeemGift("FAKE01"),
            ana.myGifts()
        )

        for (result in results) assertEquals(RemoteError.Kind.OFFLINE, kindOf(result))
        assertEquals(known, ana.status.value)
    }
}
