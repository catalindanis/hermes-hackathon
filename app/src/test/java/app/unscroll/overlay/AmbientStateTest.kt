package app.unscroll.overlay

import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class AmbientStateTest {
    private fun d(id: InterventionId, variant: String = "default", vararg params: Pair<String, Double>) =
        InterventionDecision(id, variant, mapOf(*params))

    @Test
    fun noDecisionsMeansEverythingOff() {
        assertEquals(AmbientState(), AmbientState.from(emptyList()))
    }

    @Test
    fun tintTakesVariantAndAlpha() {
        val state = AmbientState.from(listOf(d(InterventionId.TINT_FADE, "warm", "alpha" to 0.3)))
        assertEquals(Tint(TintVariant.WARM, 0.3f), state.tint)
    }

    @Test
    fun defaultAndUnknownVariantsAreMuted() {
        assertEquals(TintVariant.MUTED, TintVariant.of("default"))
        assertEquals(TintVariant.MUTED, TintVariant.of("muted"))
        assertEquals(TintVariant.MUTED, TintVariant.of("something-new"))
    }

    @Test
    fun tintAlphaIsCappedAtTouchThroughLimit() {
        val state = AmbientState.from(listOf(d(InterventionId.TINT_FADE, "muted", "alpha" to 1.5)))
        assertEquals(AmbientState.MAX_TOUCH_THROUGH_ALPHA, state.tint?.alpha)
    }

    @Test
    fun zeroOrMissingAlphaHidesTint() {
        assertNull(AmbientState.from(listOf(d(InterventionId.TINT_FADE, "muted", "alpha" to 0.0))).tint)
        assertNull(AmbientState.from(listOf(d(InterventionId.TINT_FADE))).tint)
    }

    @Test
    fun timeBarProgressIsClamped() {
        assertEquals(
            0.4f,
            AmbientState.from(listOf(d(InterventionId.TIME_BAR, "default", "progress" to 0.4))).timeBarProgress
        )
        assertEquals(
            1f,
            AmbientState.from(listOf(d(InterventionId.TIME_BAR, "default", "progress" to 3.0))).timeBarProgress
        )
        assertEquals(0f, AmbientState.from(listOf(d(InterventionId.TIME_BAR))).timeBarProgress)
        assertEquals(
            0f,
            AmbientState.from(listOf(d(InterventionId.TIME_BAR, "default", "progress" to Double.NaN))).timeBarProgress
        )
    }

    @Test
    fun grayscaleAndPulseFlags() {
        val state = AmbientState.from(
            listOf(
                d(InterventionId.SYSTEM_GRAYSCALE),
                d(
                    InterventionId.HAPTIC_PULSE,
                    "default",
                    "pulse" to 1.0
                )
            )
        )
        assertTrue(state.grayscale)
        assertTrue(state.pulse)
        assertNull(state.tint)
        assertNull(state.timeBarProgress)
    }

    @Test
    fun cardDecisionsAreIgnored() {
        val state = AmbientState.from(listOf(d(InterventionId.OPEN_PAUSE, "pause_one_breath", "seconds" to 5.0)))
        assertEquals(AmbientState(), state)
        assertFalse(state.pulse)
    }
}
