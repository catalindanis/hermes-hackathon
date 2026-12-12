package app.unscroll.sensing

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class EventWindowTest {
    private val window = EventWindow(overlapMs = 2_000)

    private fun ev(t: Long) = ResumeEvent("pkg", t)

    @Test
    fun firstQueryLooksBackOnlyTheOverlap() {
        assertEquals(8_000L, window.range(10_000).first)
        assertEquals(9_999L, window.range(10_000).last)
    }

    @Test
    fun eventReReadInsideTheOverlapIsDropped() {
        window.accept(listOf(ev(9_500)), now = 10_000)
        assertTrue(window.accept(listOf(ev(9_500)), now = 11_000).isEmpty())
    }

    @Test
    fun lateWrittenEventInsideTheOverlapIsKept() {
        window.accept(listOf(ev(9_000)), now = 10_000)
        // Written after the first query ran, but timestamped before its end.
        assertEquals(listOf(ev(9_800)), window.accept(listOf(ev(9_000), ev(9_800)), now = 11_000))
    }

    @Test
    fun nextQueryStartsAnOverlapBeforeTheLastEnd() {
        window.accept(emptyList(), now = 10_000)
        assertEquals(8_000L, window.range(11_000).first)
    }

    @Test
    fun firstQueryAfterALongPauseCoversTheWholeGap() {
        window.accept(emptyList(), now = 10_000)
        // Screen off for a minute: no polls, so the next range still starts at the last end minus overlap.
        assertEquals(8_000L, window.range(70_000).first)
    }
}
