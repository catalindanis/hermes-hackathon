package app.unscroll.overlay

import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId

enum class TintVariant {
    /** Warm gray: feels like the colour draining away. Also the fallback for `default` and unknown ids. */
    MUTED,

    /** Soft amber, like an evening light. */
    WARM;

    companion object {
        fun of(variantId: String): TintVariant = if (variantId == "warm") WARM else MUTED
    }
}

data class Tint(val variant: TintVariant, val alpha: Float)

/**
 * What the ambient layers should show after one batch of decisions. Layers (tint, bar, grayscale) are on only while
 * their decision is in the batch. A haptic pulse is a one-off.
 */
data class AmbientState(
    val tint: Tint? = null,
    /** Fill fraction of the time bar, 0..1, or null to hide it. */
    val timeBarProgress: Float? = null,
    val grayscale: Boolean = false,
    val pulse: Boolean = false
) {
    companion object {
        /** Android 12+ only passes touches through an untrusted overlay whose opacity is at most this. */
        const val MAX_TOUCH_THROUGH_ALPHA = 0.8f

        fun from(decisions: List<InterventionDecision>): AmbientState {
            var state = AmbientState()
            for (decision in decisions) {
                state = when (decision.id) {
                    InterventionId.TINT_FADE -> {
                        val alpha = decision.params["alpha"]?.toFloat()?.coerceIn(0f, MAX_TOUCH_THROUGH_ALPHA) ?: 0f
                        state.copy(tint = if (alpha > 0f) Tint(TintVariant.of(decision.variantId), alpha) else null)
                    }
                    InterventionId.TIME_BAR ->
                        state.copy(
                            timeBarProgress = decision.params["progress"]?.toFloat()
                                ?.takeIf { !it.isNaN() }?.coerceIn(0f, 1f) ?: 0f
                        )
                    InterventionId.SYSTEM_GRAYSCALE -> state.copy(grayscale = true)
                    InterventionId.HAPTIC_PULSE -> state.copy(pulse = true)
                    // Cards are rendered by #15.
                    else -> state
                }
            }
            return state
        }
    }
}
