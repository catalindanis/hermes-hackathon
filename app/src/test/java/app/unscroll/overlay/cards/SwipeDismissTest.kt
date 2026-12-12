package app.unscroll.overlay.cards

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class SwipeDismissTest {
    private val chip = setOf(SwipeDirection.LEFT, SwipeDirection.RIGHT, SwipeDirection.UP)
    private val sheet = setOf(SwipeDirection.DOWN)
    private val extent = 1000f
    private val fling = 2500f

    @Test
    fun `the chip moves left, right and up but not down`() {
        assertEquals(-40f, SwipeDismiss.clamp(-40f, SwipeAxis.HORIZONTAL, chip))
        assertEquals(40f, SwipeDismiss.clamp(40f, SwipeAxis.HORIZONTAL, chip))
        assertEquals(-40f, SwipeDismiss.clamp(-40f, SwipeAxis.VERTICAL, chip))
        assertEquals(0f, SwipeDismiss.clamp(40f, SwipeAxis.VERTICAL, chip))
    }

    @Test
    fun `the sheet moves only down`() {
        assertEquals(40f, SwipeDismiss.clamp(40f, SwipeAxis.VERTICAL, sheet))
        assertEquals(0f, SwipeDismiss.clamp(-40f, SwipeAxis.VERTICAL, sheet))
        assertEquals(0f, SwipeDismiss.clamp(40f, SwipeAxis.HORIZONTAL, sheet))
        assertEquals(0f, SwipeDismiss.clamp(-40f, SwipeAxis.HORIZONTAL, sheet))
    }

    @Test
    fun `the first movement picks the axis`() {
        assertEquals(SwipeAxis.HORIZONTAL, SwipeDismiss.lockAxis(10f, -4f))
        assertEquals(SwipeAxis.VERTICAL, SwipeDismiss.lockAxis(3f, -9f))
    }

    @Test
    fun `a drag past the distance closes, in either direction`() {
        assertTrue(SwipeDismiss.shouldDismiss(350f, extent, 0f, fling))
        assertTrue(SwipeDismiss.shouldDismiss(-500f, extent, 0f, fling))
    }

    @Test
    fun `a short slow drag springs back`() {
        assertFalse(SwipeDismiss.shouldDismiss(349f, extent, 100f, fling))
        assertFalse(SwipeDismiss.shouldDismiss(-100f, extent, -100f, fling))
    }

    @Test
    fun `a short fling the way it was dragged closes`() {
        assertTrue(SwipeDismiss.shouldDismiss(50f, extent, 2500f, fling))
        assertTrue(SwipeDismiss.shouldDismiss(-50f, extent, -3000f, fling))
    }

    @Test
    fun `a fling back toward its place does not close`() {
        assertFalse(SwipeDismiss.shouldDismiss(50f, extent, -3000f, fling))
    }

    @Test
    fun `no movement or no size never closes`() {
        // A drag toward a blocked side is clamped to 0, so even a fast one does nothing.
        assertFalse(SwipeDismiss.shouldDismiss(0f, extent, 5000f, fling))
        assertFalse(SwipeDismiss.shouldDismiss(400f, 0f, 0f, fling))
    }

    @Test
    fun `the card fades as it leaves`() {
        assertEquals(1f, SwipeDismiss.alpha(0f, extent))
        assertEquals(SwipeDismiss.MIN_ALPHA, SwipeDismiss.alpha(-extent, extent), 0.0001f)
        assertEquals(SwipeDismiss.MIN_ALPHA, SwipeDismiss.alpha(2 * extent, extent), 0.0001f)
        assertEquals(1f, SwipeDismiss.alpha(300f, 0f))
    }
}
