package app.unscroll.sensing

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import org.junit.Test

class ForegroundTrackerTest {
    private val insta = "com.instagram.android"
    private val tiktok = "com.zhiliaoapp.musically"
    private val tracker = ForegroundTracker(setOf(insta, tiktok))

    private fun ev(pkg: String, t: Long) = ResumeEvent(pkg, t)

    @Test
    fun targetResumeEntersTarget() {
        val change = tracker.onEvents(listOf(ev(insta, 10)))
        assertIs<ForegroundChange.EnteredTarget>(change)
        assertEquals(insta, change.event.packageName)
    }

    @Test
    fun otherAppResumeLeavesTarget() {
        tracker.onEvents(listOf(ev(insta, 10)))
        assertIs<ForegroundChange.LeftTarget>(tracker.onEvents(listOf(ev("com.android.launcher", 20))))
        assertEquals(false, tracker.inTarget)
    }

    @Test
    fun sameTargetAgainIsNoChange() {
        tracker.onEvents(listOf(ev(insta, 10)))
        assertNull(tracker.onEvents(listOf(ev(insta, 20))))
    }

    @Test
    fun nonTargetToNonTargetIsNoChange() {
        tracker.onEvents(listOf(ev("a", 10)))
        assertNull(tracker.onEvents(listOf(ev("b", 20))))
    }

    @Test
    fun emptyBatchIsNoChange() {
        assertNull(tracker.onEvents(emptyList()))
    }

    @Test
    fun latestEventWinsEvenWhenUnsorted() {
        val change = tracker.onEvents(listOf(ev(tiktok, 30), ev("launcher", 20), ev(insta, 10)))
        assertIs<ForegroundChange.EnteredTarget>(change)
        assertEquals(tiktok, tracker.foregroundPackage)
    }

    @Test
    fun targetToOtherAndBackWithinOnePollIsANewOpen() {
        tracker.onEvents(listOf(ev(insta, 10)))
        assertIs<ForegroundChange.EnteredTarget>(tracker.onEvents(listOf(ev("launcher", 20), ev(tiktok, 30))))
    }

    @Test
    fun directSwitchToAnotherTargetIsANewOpen() {
        tracker.onEvents(listOf(ev(insta, 10)))
        val change = tracker.onEvents(listOf(ev(tiktok, 20)))
        assertIs<ForegroundChange.EnteredTarget>(change)
        assertEquals(tiktok, change.event.packageName)
    }

    @Test
    fun changedTargetsApplyToTheNextEvents() {
        tracker.targets = setOf("x")
        assertIs<ForegroundChange.EnteredTarget>(tracker.onEvents(listOf(ev("x", 10))))
        assertIs<ForegroundChange.LeftTarget>(tracker.onEvents(listOf(ev(insta, 20))))
    }

    @Test
    fun resetMakesNextResumeAFreshOpen() {
        tracker.onEvents(listOf(ev(insta, 10)))
        tracker.reset()
        assertIs<ForegroundChange.EnteredTarget>(tracker.onEvents(listOf(ev(insta, 20))))
    }

    @Test
    fun pollScheduleIsSlowerWhenIdleAndStopsWhenScreenOff() {
        assertEquals(
            1_000,
            PollSchedule.nextDelayMs(inTarget = true, screenOn = true, activeMs = 1_000, idleMs = 1_500)
        )
        assertEquals(
            1_500,
            PollSchedule.nextDelayMs(inTarget = false, screenOn = true, activeMs = 1_000, idleMs = 1_500)
        )
        assertNull(PollSchedule.nextDelayMs(inTarget = true, screenOn = false, activeMs = 1_000, idleMs = 1_500))
        assertNull(PollSchedule.nextDelayMs(inTarget = false, screenOn = false, activeMs = 1_000, idleMs = 1_500))
    }
}
