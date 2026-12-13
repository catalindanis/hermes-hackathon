package app.unscroll.access

import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import app.unscroll.engine.config.AccessConfig
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccessGateTest {
    private val install = LocalDate.of(2026, 11, 1)

    /** One minute before the end of day 27 (UTC). */
    private val lastFreeEvening = Instant.parse("2026-11-28T23:59:00Z")

    private val clock = FakeClock(lastFreeEvening)
    private val wallClock = FakeClock(Instant.parse("2026-12-13T12:00:00Z"))
    private val settings = SettingsStore(InMemoryDataStore(), emptySet())
    private val gate = AccessGate(settings, clock, wallClock, AccessConfig())

    private fun TestScope.collect(): List<AccessState> {
        val seen = mutableListOf<AccessState>()
        backgroundScope.launch { gate.state.collect { seen += it } }
        runCurrent()
        return seen
    }

    private fun TestScope.passOneMinute() {
        advanceTimeBy(60_000)
        runCurrent()
    }

    @Test
    fun beforeOnboardingTheAppIsAllowed() = runTest {
        assertEquals(AccessState(true, AccessReason.FREE, 28), gate.state.first())
    }

    @Test
    fun locksAtTheNextCheckAfterTheLastFreeDay() = runTest {
        settings.setInstallDate(install)
        val seen = collect()
        assertEquals(AccessReason.FREE, seen.last().reason)

        clock.advance(Duration.ofMinutes(1))
        passOneMinute()

        assertEquals(AccessState(false, AccessReason.LOCKED, 0), seen.last())
    }

    @Test
    fun remembersTheFirstLockedDayEvenWhenNoticedLater() = runTest {
        settings.setInstallDate(install)
        clock.advance(Duration.ofDays(8))

        collect()

        assertEquals(install.plusDays(28), settings.settings.first().lockedSince)
    }

    @Test
    fun aSettingsChangeIsSeenWithoutWaiting() = runTest {
        settings.setInstallDate(install)
        clock.advance(Duration.ofDays(1))
        val seen = collect()

        settings.setBonusDays(7)
        runCurrent()
        settings.setPlusUntil(wallClock.now().plusSeconds(90))
        runCurrent()

        assertEquals(
            listOf(AccessReason.LOCKED, AccessReason.BONUS, AccessReason.PLUS),
            seen.map { it.reason }
        )
    }

    @Test
    fun plusEndsByTheWallClockNotTheAppClock() = runTest {
        settings.setInstallDate(install)
        clock.advance(Duration.ofDays(1))
        settings.setPlusUntil(wallClock.now().plusSeconds(90))
        val seen = collect()

        clock.advance(Duration.ofDays(30))
        passOneMinute()
        assertEquals(AccessReason.PLUS, seen.last().reason)

        wallClock.advance(Duration.ofSeconds(90))
        passOneMinute()
        assertEquals(AccessReason.LOCKED, seen.last().reason)
    }
}
