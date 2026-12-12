package app.unscroll.engine.friction

import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class OpenCounterTest {
    private val start = Instant.parse("2026-12-12T10:00:00Z")
    private val halfLife = Duration.ofMinutes(180)
    private val clock = FakeClock(start)

    private fun openNow(outcome: OpenOutcome = OpenOutcome.INTENTIONAL) =
        OpenEvent("com.instagram.android", clock.now(), outcome)

    @Test
    fun aFreshOpenCountsOne() {
        assertEquals(1.0, OpenCounter.decayed(listOf(openNow()), clock.now(), halfLife))
    }

    @Test
    fun countsHalfAfterOneHalfLife() {
        val opens = listOf(openNow())
        clock.advance(halfLife)

        assertEquals(0.5, OpenCounter.decayed(opens, clock.now(), halfLife), absoluteTolerance = 1e-9)
    }

    @Test
    fun addsUpOpensOfEveryOutcome() {
        val older = openNow(OpenOutcome.DISMISSED)
        clock.advance(halfLife)
        val opens = listOf(older, openNow(OpenOutcome.IGNORED))

        assertEquals(1.5, OpenCounter.decayed(opens, clock.now(), halfLife), absoluteTolerance = 1e-9)
    }

    @Test
    fun ignoresOpensAfterNow() {
        clock.advance(halfLife)

        assertEquals(0.0, OpenCounter.decayed(listOf(openNow()), start, halfLife))
    }

    @Test
    fun rejectsAZeroHalfLife() {
        assertFailsWith<IllegalArgumentException> { OpenCounter.decayed(emptyList(), start, Duration.ZERO) }
    }
}
