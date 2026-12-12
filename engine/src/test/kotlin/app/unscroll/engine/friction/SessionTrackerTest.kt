package app.unscroll.engine.friction

import app.unscroll.engine.config.SessionConfig
import app.unscroll.engine.model.AppClosed
import app.unscroll.engine.model.AppOpened
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class SessionTrackerTest {
    private val start = Instant.parse("2026-12-12T10:00:00Z")
    private val clock = FakeClock(start)
    private val tracker = SessionTracker(SessionConfig(gapSeconds = 60), clock)

    private fun open(pkg: String = IG) = tracker.onEvent(AppOpened(pkg, clock.now()))

    private fun close(pkg: String = IG) = tracker.onEvent(AppClosed(pkg, clock.now()))

    private fun elapse(seconds: Long) = clock.advance(Duration.ofSeconds(seconds))

    private fun at(seconds: Long) = start.plusSeconds(seconds)

    @Test
    fun opensAndClosesASession() {
        assertEquals(listOf(Session(IG, start, null)), open())
        elapse(120)

        assertEquals(listOf(Session(IG, start, at(120))), close())
    }

    @Test
    fun gapShorterThanTheLimitMergesAndCounts() {
        open()
        elapse(120)
        close()
        elapse(59)

        assertEquals(listOf(Session(IG, start, null)), open())
        elapse(61)

        assertEquals(4.0, tracker.sessionMinutes())
        assertEquals(listOf(Session(IG, start, at(240))), close())
    }

    @Test
    fun gapOfTheLimitStartsANewSession() {
        open()
        elapse(120)
        close()
        elapse(60)

        assertEquals(listOf(Session(IG, at(180), null)), open())
        assertEquals(at(180), tracker.currentStart)
        assertEquals(0.0, tracker.sessionMinutes())
    }

    @Test
    fun switchingAppsKeepsTheTimerRunning() {
        open(IG)
        elapse(300)
        close(IG)
        elapse(10)
        assertEquals(listOf(Session(TIKTOK, at(310), null)), open(TIKTOK))
        elapse(290)

        assertEquals(start, tracker.currentStart)
        assertEquals(10.0, tracker.sessionMinutes())
    }

    @Test
    fun openingAnotherAppClosesTheOpenOne() {
        open(IG)
        elapse(300)

        assertEquals(listOf(Session(IG, start, at(300)), Session(TIKTOK, at(300), null)), open(TIKTOK))
        assertEquals(5.0, tracker.sessionMinutes())
    }

    @Test
    fun switchingBackAfterTheGapRecordsANewSessionForThatApp() {
        open(IG)
        elapse(10)
        open(TIKTOK)
        elapse(120)

        assertEquals(listOf(Session(TIKTOK, at(10), at(130)), Session(IG, at(130), null)), open(IG))
        assertEquals(start, tracker.currentStart)
    }

    @Test
    fun aQuickSwitchBackStartsANewSessionSoNoneOverlap() {
        open(IG)
        elapse(10)
        open(TIKTOK)
        elapse(30)

        assertEquals(listOf(Session(TIKTOK, at(10), at(40)), Session(IG, at(40), null)), open(IG))
        assertEquals(start, tracker.currentStart)
    }

    @Test
    fun timerStopsAtTheLastCloseAndResetsAfterTheGap() {
        open()
        elapse(120)
        close()

        elapse(59)
        assertEquals(2.0, tracker.sessionMinutes())

        elapse(1)
        assertEquals(0.0, tracker.sessionMinutes())
        assertNull(tracker.currentStart)
    }

    @Test
    fun ignoresRepeatedOpensAndUnmatchedCloses() {
        assertTrue(close().isEmpty())
        open()
        elapse(30)

        assertTrue(open().isEmpty())
        assertTrue(close(TIKTOK).isEmpty())
        assertEquals(start, tracker.currentStart)
    }

    private companion object {
        const val IG = "com.instagram.android"
        const val TIKTOK = "com.zhiliaoapp.musically"
    }
}
