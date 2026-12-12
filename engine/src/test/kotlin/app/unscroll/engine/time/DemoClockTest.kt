package app.unscroll.engine.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import org.junit.Test

class DemoClockTest {
    private val start = Instant.parse("2026-12-10T10:00:00Z")
    private val real = FakeClock(start, ZoneId.of("Europe/Bucharest"))
    private val clock = DemoClock(real, timeScale = 60)

    @Test
    fun followsTheRealClockUntilStarted() {
        real.advance(Duration.ofMinutes(5))

        assertEquals(real.now(), clock.now())
        assertEquals(real.zone, clock.zone)
    }

    @Test
    fun scalesTheTimeElapsedSinceTheStart() {
        clock.start()
        assertEquals(start, clock.now())

        real.advance(Duration.ofSeconds(1))
        assertEquals(start.plus(Duration.ofMinutes(1)), clock.now())

        real.advance(Duration.ofMillis(500))
        assertEquals(start.plus(Duration.ofSeconds(90)), clock.now())
    }

    @Test
    fun aSavedStartKeepsDemoTimeAfterARestart() {
        real.advance(Duration.ofMinutes(2))

        clock.start(at = start)

        assertEquals(start.plus(Duration.ofHours(2)), clock.now())
    }

    @Test
    fun convertsRealTimesAndLeavesEarlierOnesAlone() {
        clock.start()

        assertEquals(start.plus(Duration.ofHours(1)), clock.toClockTime(start.plusSeconds(60)))
        assertEquals(start.minusSeconds(60), clock.toClockTime(start.minusSeconds(60)))
    }

    @Test
    fun stoppingRestoresTheRealClock() {
        clock.start()
        real.advance(Duration.ofMinutes(1))

        clock.stop()

        assertEquals(real.now(), clock.now())
    }
}
