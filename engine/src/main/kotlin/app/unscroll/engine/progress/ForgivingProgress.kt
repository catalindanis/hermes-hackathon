package app.unscroll.engine.progress

import app.unscroll.engine.config.ProgressConfig
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.minutesIn
import app.unscroll.engine.time.Clock
import java.time.LocalDate
import kotlin.math.abs

/** Time in the target apps this week compared with last week. */
enum class TrendDirection { LESS, SAME, MORE }

/** @property halfHours the size of the difference, rounded to half-hours; 0 when [direction] is SAME. */
data class WeeklyTrend(val direction: TrendDirection, val halfHours: Int)

/**
 * Progress that can't be lost: good days add up over the month and the weekly trend only compares two weeks.
 * There are no streaks. Today is never judged, because it is not over.
 */
class ForgivingProgress(private val config: ProgressConfig, private val clock: Clock) {
    /**
     * Counts the days from the 1st of this month to yesterday that were good: no time in [targetPackages], or
     * less than the average of the seven days before (with at least `progress.minHistoryDays` of them). Days
     * without data don't count. Pass the days from a week before the 1st.
     */
    fun goodDaysThisMonth(days: List<DayUsage>, targetPackages: Set<String>): Int {
        val today = today()
        val minutes = days.associate { it.date to it.minutesIn(targetPackages) }
        return minutes.keys.count { it >= today.withDayOfMonth(1) && it < today && isGood(it, minutes) }
    }

    /**
     * Compares the seven full days before today with the seven before those, using the daily average of the
     * days with data times seven. Returns null when either week has fewer than `progress.minDaysPerWeek` days.
     */
    fun weeklyTrend(days: List<DayUsage>, targetPackages: Set<String>): WeeklyTrend? {
        val today = today()
        val thisWeek = weekMinutes(days, targetPackages, from = today.minusDays(DAYS_PER_WEEK), until = today)
        val lastWeek = weekMinutes(
            days,
            targetPackages,
            from = today.minusDays(2 * DAYS_PER_WEEK),
            until = today.minusDays(DAYS_PER_WEEK)
        )
        if (thisWeek == null || lastWeek == null) return null

        val halfHours = WeeklyGain.toHalfHours(abs(lastWeek - thisWeek))
        val direction = when {
            halfHours == 0 -> TrendDirection.SAME
            thisWeek < lastWeek -> TrendDirection.LESS
            else -> TrendDirection.MORE
        }
        return WeeklyTrend(direction, halfHours)
    }

    private fun isGood(date: LocalDate, minutes: Map<LocalDate, Int>): Boolean {
        val dayMinutes = minutes.getValue(date)
        if (dayMinutes == 0) return true

        val before = minutes.filterKeys { it >= date.minusDays(DAYS_PER_WEEK) && it < date }.values
        return before.size >= config.minHistoryDays && dayMinutes < before.average()
    }

    private fun weekMinutes(days: List<DayUsage>, packages: Set<String>, from: LocalDate, until: LocalDate): Double? {
        val week = days.filter { it.date >= from && it.date < until }.distinctBy { it.date }
        if (week.size < config.minDaysPerWeek) return null
        return week.map { it.minutesIn(packages) }.average() * DAYS_PER_WEEK
    }

    private fun today(): LocalDate = clock.now().atZone(clock.zone).toLocalDate()

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}
