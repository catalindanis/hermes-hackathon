package app.unscroll.engine.plan

import app.unscroll.engine.config.PlanConfig
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Where the person is in the 8-week plan. */
object PlanSchedule {
    private const val DAYS_PER_WEEK = 7

    /** `floor(days since install / 7) + 1`. A [today] before [installDate] counts as week 1. */
    fun week(installDate: LocalDate, today: LocalDate): Int {
        val days = ChronoUnit.DAYS.between(installDate, today).coerceAtLeast(0)
        return (days / DAYS_PER_WEEK).toInt() + 1
    }

    /** Whether [week] starts within `plan.observationDays`, so nothing adds friction yet. */
    fun isObservation(week: Int, c: PlanConfig): Boolean = (week - 1) * DAYS_PER_WEEK < c.observationDays

    /**
     * How much of the friction applies in [week], from 0.0 to 1.0. A week that starts within
     * `plan.observationDays` has none. After that it grows linearly from `plan.rampStart` to 1.0 in week
     * `plan.weeks`, and stays there.
     */
    fun rampMultiplier(week: Int, c: PlanConfig): Double {
        if (isObservation(week, c)) return 0.0
        if (week >= c.weeks) return 1.0

        val firstRampWeek = (c.observationDays + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK + 1
        val progress = (week - firstRampWeek).toDouble() / (c.weeks - firstRampWeek)
        return c.rampStart + (1.0 - c.rampStart) * progress
    }
}
