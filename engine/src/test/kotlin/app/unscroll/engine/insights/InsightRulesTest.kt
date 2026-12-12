package app.unscroll.engine.insights

import app.unscroll.engine.model.Session
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class InsightRulesTest {
    private val longestScroll = LongestScrollTimeRule(minSessionsPerHour = 2, minExtraMinutes = 5)
    private val mostOpened = MostOpenedDayRule(minOpens = 5, minExtraOpens = 2)
    private val improvement = ImprovementRule(minDaysPerWeek = 3, minImprovementMinutes = 5)

    @Test
    fun longestScrollPicksTheHourWithTheLongestSessionsNotTheMostSessions() {
        val sessions = List(6) { session(it, hour = 9, minutes = 10) } +
            session(0, hour = 18, minutes = 40) + session(1, hour = 18, minutes = 40)

        val insight = longestScroll.evaluate(weekData(sessions = sessions))

        // Overall average: 140 minutes over 8 sessions = 17.5.
        assertEquals(Insight("longest_scroll_time", 1 - 17.5 / 40, mapOf("hour" to 18)), insight)
    }

    @Test
    fun longestScrollUsesTheLocalHour() {
        val sessions = List(2) { session(it, hour = 16, minutes = 30) } + session(2, hour = 6, minutes = 5)

        val insight = longestScroll.evaluate(weekData(sessions = sessions, zone = ZoneId.of("UTC+02:00")))

        assertEquals(18, insight?.args?.get("hour"))
    }

    @Test
    fun longestScrollNeedsEnoughSessionsInOneHour() {
        val sessions = listOf(session(0, hour = 9, minutes = 5), session(1, hour = 18, minutes = 40))

        assertNull(longestScroll.evaluate(weekData(sessions = sessions)))
        assertNull(longestScroll.evaluate(weekData()))
    }

    @Test
    fun longestScrollIsSilentWhenNoHourStandsOut() {
        val sessions = List(3) { session(it, hour = 9, minutes = 10) } +
            List(3) { session(it, hour = 18, minutes = 10) }

        assertNull(longestScroll.evaluate(weekData(sessions = sessions)))
    }

    @Test
    fun longestScrollIsSilentForASmallDifference() {
        val sessions = List(3) { session(it, hour = 9, minutes = 10) } +
            List(3) { session(it, hour = 18, minutes = 14) }

        assertNull(longestScroll.evaluate(weekData(sessions = sessions)))
    }

    @Test
    fun longestScrollIgnoresRunningSessions() {
        val running = List(3) { Session(APP, at(it, hour = 18), end = null) }

        assertNull(longestScroll.evaluate(weekData(sessions = running)))
    }

    @Test
    fun mostOpenedDayIsThePeakWeekday() {
        val days = List(4) { usage(it, minutes = 10) }
        val opens = opens(day = 0, count = 2) + opens(day = 2, count = 6) + opens(day = 3, count = 2)

        val insight = mostOpened.evaluate(weekData(days = days, opens = opens))

        // 10 opens over 4 days with data = 2.5 a day; day 2 is a Wednesday.
        assertEquals(Insight("most_opened_day", 1 - 2.5 / 6, mapOf("dayOfWeek" to 3)), insight)
    }

    @Test
    fun mostOpenedDayNeedsEnoughOpens() {
        val days = List(4) { usage(it, minutes = 10) }

        assertNull(mostOpened.evaluate(weekData(days = days, opens = opens(day = 0, count = 4))))
    }

    @Test
    fun mostOpenedDayIsSilentWhenEveryDayIsAlike() {
        val opens = (0..6).flatMap { opens(day = it, count = 3) }

        assertNull(mostOpened.evaluate(weekData(opens = opens)))
    }

    @Test
    fun mostOpenedDayIsSilentForASmallDifference() {
        val oneMore = (0..5).flatMap { opens(day = it, count = 3) } + opens(day = 6, count = 4)
        val fewOpens = opens(0, count = 2) + opens(1, count = 1) + opens(2, count = 1) + opens(3, count = 1)

        assertNull(mostOpened.evaluate(weekData(days = List(7) { usage(it, minutes = 10) }, opens = oneMore)))
        assertNull(mostOpened.evaluate(weekData(days = List(7) { usage(it, minutes = 10) }, opens = fewOpens)))
    }

    @Test
    fun mostOpenedDayIsSilentForATie() {
        val days = List(5) { usage(it, minutes = 10) }
        val opens = opens(day = 0, count = 6) + opens(day = 1, count = 6)

        assertNull(mostOpened.evaluate(weekData(days = days, opens = opens)))
    }

    @Test
    fun improvementComparesTheDailyAverages() {
        // Fewer days this week must not count as an improvement by itself.
        val data = weekData(
            days = List(3) { usage(it, minutes = 60) },
            previousDays = List(7) { usage(it - 7, minutes = 80) }
        )

        val insight = improvement.evaluate(data)

        assertEquals(Insight("improvement_vs_last_week", 0.25, mapOf("minutesPerDay" to 20)), insight)
    }

    @Test
    fun improvementIsSilentForAWorseOrSimilarWeek() {
        val previous = List(3) { usage(it - 7, minutes = 60) }

        assertNull(improvement.evaluate(weekData(List(3) { usage(it, minutes = 90) }, previous)))
        assertNull(improvement.evaluate(weekData(List(3) { usage(it, minutes = 57) }, previous)))
    }

    @Test
    fun improvementNeedsEnoughDaysInBothWeeks() {
        val three = List(3) { usage(it, minutes = 10) }
        val two = List(2) { usage(it - 7, minutes = 90) }

        assertNull(improvement.evaluate(weekData(days = three, previousDays = two)))
        assertNull(improvement.evaluate(weekData(days = two, previousDays = three)))
    }
}
