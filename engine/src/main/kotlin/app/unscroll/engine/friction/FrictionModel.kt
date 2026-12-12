package app.unscroll.engine.friction

import app.unscroll.engine.config.FrictionConfig

object FrictionModel {
    /**
     * Friction from 0.0 to 1.0: the weighted sum of session length, recent opens and the danger zone. Length and
     * opens grow linearly until `friction.sessionFullMinutes` and `friction.opensFull`. The plan's ramp
     * multiplier is not applied here.
     */
    fun level(i: FrictionInputs, c: FrictionConfig): Double {
        val session = (i.sessionMinutes / c.sessionFullMinutes).coerceIn(0.0, 1.0)
        val opens = (i.opensToday / c.opensFull).coerceIn(0.0, 1.0)
        val dangerZone = if (i.inDangerZone) 1.0 else 0.0

        val weighted = c.weights.session * session + c.weights.opens * opens + c.weights.dangerZone * dangerZone
        return weighted.coerceIn(0.0, 1.0)
    }
}
