package app.unscroll.sensing

import app.unscroll.engine.config.SessionConfig
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class HistoryReplayTest {
    private val insta = "com.instagram.android"
    private val tiktok = "com.zhiliaoapp.musically"
    private val launcher = "com.android.launcher"
    private val targets = setOf(insta, tiktok)
    private val config = SessionConfig(gapSeconds = 60)

    private fun s(seconds: Long) = seconds * 1000
    private fun t(seconds: Long) = Instant.ofEpochMilli(s(seconds))
    private fun resume(pkg: String, seconds: Long) = ResumeEvent(pkg, s(seconds))
    private fun open(pkg: String, seconds: Long) = OpenEvent(pkg, t(seconds), OpenOutcome.IGNORED)

    @Test
    fun opensAndSessionsOfTargetsOnly() {
        val events = listOf(
            resume(launcher, 0),
            resume(insta, 100),
            resume(launcher, 400),
            resume("com.other", 500),
            resume(tiktok, 1000),
            ScreenOffEvent(s(1300))
        )

        val result = HistoryReplay.replay(events, targets, config, endMillis = s(5000))

        assertEquals(listOf(open(insta, 100), open(tiktok, 1000)), result.opens)
        assertEquals(listOf(Session(insta, t(100), t(400)), Session(tiktok, t(1000), t(1300))), result.sessions)
    }

    @Test
    fun aShortBreakResumesTheSameSessionButCountsAsAnOpen() {
        val events = listOf(resume(insta, 0), resume(launcher, 100), resume(insta, 130), resume(launcher, 200))

        val result = HistoryReplay.replay(events.shuffled(kotlin.random.Random(1)), targets, config, s(1000))

        assertEquals(listOf(open(insta, 0), open(insta, 130)), result.opens)
        assertEquals(listOf(Session(insta, t(0), t(200))), result.sessions)
    }

    @Test
    fun directSwitchBetweenTargetsClosesTheFirst() {
        val result = HistoryReplay.replay(listOf(resume(insta, 0), resume(tiktok, 50)), targets, config, s(80))

        assertEquals(listOf(open(insta, 0), open(tiktok, 50)), result.opens)
        assertEquals(listOf(Session(insta, t(0), t(50)), Session(tiktok, t(50), t(80))), result.sessions)
    }

    @Test
    fun screenOffEndsTheSessionAndTheNextResumeIsAFreshOpen() {
        val events = listOf(resume(insta, 0), ScreenOffEvent(s(100)), resume(insta, 500), ScreenOffEvent(s(600)))

        val result = HistoryReplay.replay(events, targets, config, s(1000))

        assertEquals(listOf(open(insta, 0), open(insta, 500)), result.opens)
        assertEquals(listOf(Session(insta, t(0), t(100)), Session(insta, t(500), t(600))), result.sessions)
    }

    @Test
    fun aSessionStillOpenAtTheEndClosesAtTheEnd() {
        val result = HistoryReplay.replay(listOf(resume(insta, 10)), targets, config, endMillis = s(70))

        assertEquals(listOf(Session(insta, t(10), t(70))), result.sessions)
    }

    @Test
    fun noEventsNoHistory() {
        assertEquals(ReplayResult(emptyList(), emptyList()), HistoryReplay.replay(emptyList(), targets, config, s(10)))
    }

    @Test
    fun firstExitIsTheNextOtherAppOrScreenOff() {
        val events = listOf(resume(insta, 0), resume(insta, 20), resume(launcher, 40), ScreenOffEvent(s(60)))

        assertEquals(s(40), HistoryReplay.firstExitAfter(events, insta, startMillis = s(5)))
        assertEquals(s(60), HistoryReplay.firstExitAfter(listOf(ScreenOffEvent(s(60))), insta, s(5)))
        assertNull(HistoryReplay.firstExitAfter(listOf(resume(insta, 20)), insta, s(5)))
        assertNull(HistoryReplay.firstExitAfter(listOf(resume(launcher, 2)), insta, s(5))) // before the start
    }
}
