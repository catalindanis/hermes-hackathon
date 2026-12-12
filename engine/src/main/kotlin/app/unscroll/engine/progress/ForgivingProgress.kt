package app.unscroll.engine.progress

import app.unscroll.engine.config.ProgressConfig
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.minutesIn
import app.unscroll.engine.time.Clock
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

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
        return goodDays(days, targetPackages, today.withDayOfMonth(1), today).count { it.value }
    }

    /**
     * Whether each day from [from] (inclusive) to [until] (exclusive) that has data was good, by the same rule as
     * [goodDaysThisMonth]. Days without data are left out. Pass the days from a week before [from].
     */
    fun goodDays(
        days: List<DayUsage>,
        targetPackages: Set<String>,
        from: LocalDate,
        until: LocalDate
    ): Map<LocalDate, Boolean> {
        val minutes = days.associate { it.date to it.minutesIn(targetPackages) }
        return minutes.keys.filter { it >= from && it < until }.sorted().associateWith { isGood(it, minutes) }
    }

    /**
     * Compares the seven full days before today with the seven before those. Returns null when either week has
     * fewer than `progress.minDaysPerWeek` days with data.
     */
    fun weeklyTrend(days: List<DayUsage>, targetPackages: Set<String>): WeeklyTrend? {
        val (thisWeek, lastWeek) = weeks(days, targetPackages, today().minusDays(DAYS_PER_WEEK)) ?: return null

        val halfHours = WeeklyGain.toHalfHours(abs(lastWeek - thisWeek).toDouble())
        val direction = when {
            halfHours == 0 -> TrendDirection.SAME
            thisWeek < lastWeek -> TrendDirection.LESS
            else -> TrendDirection.MORE
        }
        return WeeklyTrend(direction, halfHours)
    }

    /**
     * The half-hours gained in the week from [weekStart] compared with the week before, for
     * `submit_weekly_gain`. It uses the same week minutes as [weeklyTrend], so the shared number agrees with
     * what the person sees. Returns null when either week has too few days with data.
     */
    fun weeklyGain(days: List<DayUsage>, targetPackages: Set<String>, weekStart: LocalDate): Int? {
        val (thisWeek, lastWeek) = weeks(days, targetPackages, weekStart) ?: return null
        return WeeklyGain.halfHours(thisWeek, lastWeek)
    }

    private fun isGood(date: LocalDate, minutes: Map<LocalDate, Int>): Boolean {
        val dayMinutes = minutes.getValue(date)
        if (dayMinutes == 0) return true

        val before = minutes.filterKeys { it >= date.minusDays(DAYS_PER_WEEK) && it < date }.values
        return before.size >= config.minHistoryDays && dayMinutes < before.average()
    }

    /** Minutes of the week from [weekStart] and of the week before, or null if either has too few days. */
    private fun weeks(days: List<DayUsage>, packages: Set<String>, weekStart: LocalDate): Pair<Int, Int>? {
        val thisWeek = weekMinutes(days, packages, weekStart) ?: return null
        val lastWeek = weekMinutes(days, packages, weekStart.minusDays(DAYS_PER_WEEK)) ?: return null
        return thisWeek to lastWeek
    }

    /** The daily average of the days with data times seven, so a week with a missing day is not a gain. */
    private fun weekMinutes(days: List<DayUsage>, packages: Set<String>, from: LocalDate): Int? {
        val week = days.filter { it.date >= from && it.date < from.plusDays(DAYS_PER_WEEK) }.distinctBy { it.date }
        if (week.size < config.minDaysPerWeek) return null
        return (week.map { it.minutesIn(packages) }.average() * DAYS_PER_WEEK).roundToInt()
    }

    private fun today(): LocalDate = clock.now().atZone(clock.zone).toLocalDate()

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}
