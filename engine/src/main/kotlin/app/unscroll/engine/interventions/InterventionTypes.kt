package app.unscroll.engine.interventions

import app.unscroll.engine.friction.FrictionInputs
import java.time.Instant

enum class InterventionId {
    TIME_BAR,
    HAPTIC_PULSE,
    TINT_FADE,
    SYSTEM_GRAYSCALE,
    OPEN_PAUSE,
    WIND_DOWN,
    STOPPING_POINT,
    SOFT_LANDING
}

data class InterventionDecision(val id: InterventionId, val variantId: String, val params: Map<String, Double>)

/** The state of the current target-app session, as the intervention policy sees it. */
data class SessionContext(val pkg: String, val sessionStart: Instant, val inputs: FrictionInputs)
