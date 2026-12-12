package app.unscroll.engine.progress

import app.unscroll.engine.config.ProgressConfig
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.time.FakeClock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class ForgivingProgressTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val today = LocalDate.of(2026, 12, 12)
    private val clock = FakeClock(today.atTime(15, 0).atZone(zone).toInstant(), zone)
    private val progress = ForgivingProgress(ProgressConfig(minHistoryDays = 3, minDaysPerWeek = 3), clock)
    private val targets = setOf(APP)

    private fun day(date: LocalDate, minutes: Int) = DayUsage(date, mapOf(APP to minutes, OTHER to 999), emptyList())

    /** One day per entry, [minutes] in order from [from]. */
    private fun days(from: LocalDate, vararg minutes: Int) =
        minutes.mapIndexed { i, m -> day(from.plusDays(i.toLong()), m) }

    @Test
    fun aDayBelowTheAverageOfTheWeekBeforeIsGood() {
        // Nov 28..30 at 60 minutes, then Dec 1 = 50 (good), Dec 2 = 70 (not good).
        val history = days(LocalDate.of(2026, 11, 28), 60, 60, 60, 50, 70)

        assertEquals(1, progress.goodDaysThisMonth(history, targets))
    }

    @Test
    fun equalToTheAverageIsNotGoodButZeroAlwaysIs() {
        // Dec 1 = 60 equals the average (not good); Dec 2 = 0 is good.
        val history = days(LocalDate.of(2026, 11, 28), 60, 60, 60, 60, 0)

        assertEquals(1, progress.goodDaysThisMonth(history, targets))
    }

    @Test
    fun goodDaysMarksEachDayWithDataInTheRange() {
        // Nov 28..30 at 60 minutes, Dec 1 = 50 (good), Dec 2 = 70 (not good), Dec 3 has no data.
        val history = days(LocalDate.of(2026, 11, 28), 60, 60, 60, 50, 70)

        val marks = progress.goodDays(history, targets, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 4))

        assertEquals(
            mapOf(
                LocalDate.of(2026, 11, 30) to false,
                LocalDate.of(2026, 12, 1) to true,
                LocalDate.of(2026, 12, 2) to false
            ),
            marks
        )
    }

    @Test
    fun aZeroDayNeedsNoHistory() {
        assertEquals(1, progress.goodDaysThisMonth(days(LocalDate.of(2026, 12, 1), 0, 30), targets))
    }

    @Test
    fun needsEnoughHistory() {
        val history = days(LocalDate.of(2026, 12, 1), 60, 60, 10)

        assertEquals(0, progress.goodDaysThisMonth(history, targets))
    }

    @Test
    fun todayAndLastMonthAreNotCounted() {
        val history = days(LocalDate.of(2026, 11, 26), 60, 60, 60, 10, 10) + day(today, 0)

        // Nov 29 and 30 are good but last month; today is not over.
        assertEquals(0, progress.goodDaysThisMonth(history, targets))
    }

    @Test
    fun goodDaysAddUpWithoutStreaks() {
        // Good, not good, good, good: a day in between doesn't reset anything.
        val history = days(LocalDate.of(2026, 11, 28), 60, 60, 60, 40, 90, 40, 0)

        assertEquals(3, progress.goodDaysThisMonth(history, targets))
    }

    @Test
    fun trendShowsLessTimeInHalfHours() {
        val lastWeek = days(today.minusDays(14), *IntArray(7) { 60 })
        val thisWeek = days(today.minusDays(7), *IntArray(7) { 50 })

        // 70 minutes less over the week: 2 half-hours.
        assertEquals(WeeklyTrend(TrendDirection.LESS, 2), progress.weeklyTrend(lastWeek + thisWeek, targets))
    }

    @Test
    fun trendShowsMoreTime() {
        val lastWeek = days(today.minusDays(14), *IntArray(7) { 50 })
        val thisWeek = days(today.minusDays(7), *IntArray(7) { 60 })

        assertEquals(WeeklyTrend(TrendDirection.MORE, 2), progress.weeklyTrend(lastWeek + thisWeek, targets))
    }

    @Test
    fun aSmallDifferenceIsTheSame() {
        val lastWeek = days(today.minusDays(14), *IntArray(7) { 60 })
        val thisWeek = days(today.minusDays(7), *IntArray(7) { 58 })

        assertEquals(WeeklyTrend(TrendDirection.SAME, 0), progress.weeklyTrend(lastWeek + thisWeek, targets))
    }

    @Test
    fun trendScalesWeeksWithMissingDaysAndLeavesTodayOut() {
        val lastWeek = days(today.minusDays(14), 60, 60, 60)
        val thisWeek = days(today.minusDays(3), 30, 30, 30) + day(today, 500)

        // 30 minutes a day less over 7 days = 210 minutes = 7 half-hours.
        assertEquals(WeeklyTrend(TrendDirection.LESS, 7), progress.weeklyTrend(lastWeek + thisWeek, targets))
    }

    @Test
    fun weeklyGainUsesTheSameScaledWeeksAsTheTrend() {
        val monday = LocalDate.of(2026, 11, 30)
        val lastWeek = days(monday.minusDays(7), *IntArray(7) { 60 })
        // Three days at 60: a plain sum would look like a 240-minute gain, the scaled week is the same.
        val thisWeek = days(monday, 60, 60, 60)

        assertEquals(0, progress.weeklyGain(lastWeek + thisWeek, targets, monday))
        assertEquals(2, progress.weeklyGain(lastWeek + days(monday, *IntArray(7) { 50 }), targets, monday))
        assertNull(progress.weeklyGain(days(monday, 60, 60), targets, monday))
    }

    @Test
    fun noTrendWithTooFewDays() {
        val lastWeek = days(today.minusDays(14), 60, 60)
        val thisWeek = days(today.minusDays(7), *IntArray(7) { 30 })

        assertNull(progress.weeklyTrend(lastWeek + thisWeek, targets))
        assertNull(progress.weeklyTrend(emptyList(), targets))
    }

    private companion object {
        const val APP = "com.instagram.android"
        const val OTHER = "com.example.notes"
    }
}
