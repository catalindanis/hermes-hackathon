package app.unscroll.engine.friction

data class FrictionInputs(
    /** Current continuous session in a target app. */
    val sessionMinutes: Double,
    /** Decayed count of opens (half-life: `friction.opensHalfLifeMinutes`). */
    val opensToday: Double,
    /** 1..`plan.weeks`, and beyond. */
    val planWeek: Int,
    val inDangerZone: Boolean
)
