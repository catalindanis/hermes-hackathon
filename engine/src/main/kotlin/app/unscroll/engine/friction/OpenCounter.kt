package app.unscroll.engine.friction

import app.unscroll.engine.model.OpenEvent
import java.time.Duration
import java.time.Instant
import kotlin.math.pow

object OpenCounter {
    /**
     * Counts [opens] so that each one is worth half as much after every [halfLife]. All outcomes count;
     * opens after [now] do not.
     */
    fun decayed(opens: List<OpenEvent>, now: Instant, halfLife: Duration): Double {
        require(!halfLife.isZero && !halfLife.isNegative) { "halfLife must be positive" }
        val halfLifeMillis = halfLife.toMillis().toDouble()
        return opens.filter { !it.at.isAfter(now) }
            .sumOf { 0.5.pow(Duration.between(it.at, now).toMillis() / halfLifeMillis) }
    }
}
