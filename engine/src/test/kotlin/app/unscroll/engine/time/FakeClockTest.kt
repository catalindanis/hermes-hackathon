package app.unscroll.engine.time

import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import org.junit.Test

class FakeClockTest {
    private val start = Instant.parse("2026-12-12T10:00:00Z")

    @Test
    fun staysStillUntilMoved() {
        val clock = FakeClock(start)

        assertEquals(start, clock.now())
        assertEquals(start, clock.now())
    }

    @Test
    fun setAndAdvanceMoveTime() {
        val clock = FakeClock()

        clock.set(start)
        clock.advance(Duration.ofMinutes(10))

        assertEquals(start.plusSeconds(600), clock.now())
    }
}
