package app.unscroll.engine.progress

import kotlin.math.floor

/** Time gained compared with last week, in the rounded form that may leave the device. */
object WeeklyGain {
    private const val MINUTES_PER_HALF_HOUR = 30.0

    /**
     * Minutes gained ([lastWeekMinutes] − [thisWeekMinutes]) rounded to the nearest half-hour, a quarter-hour
     * rounding up. A week with more time gives 0: gains are shared, losses are not.
     */
    fun halfHours(thisWeekMinutes: Int, lastWeekMinutes: Int): Int =
        toHalfHours((lastWeekMinutes - thisWeekMinutes).toDouble())

    /** [minutes] rounded to the nearest half-hour, 0 for anything not above 0. */
    internal fun toHalfHours(minutes: Double): Int =
        if (minutes <= 0) 0 else floor(minutes / MINUTES_PER_HALF_HOUR + 0.5).toInt()
}
