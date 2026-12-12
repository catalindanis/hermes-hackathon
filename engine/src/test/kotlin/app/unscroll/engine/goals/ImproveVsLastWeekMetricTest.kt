package app.unscroll.engine.goals

import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class ImproveVsLastWeekMetricTest {
    private val metric = ImproveVsLastWeekMetric(CATEGORIES)
    private val goal = params("""{ "category": "social", "weeklyMinutes": 70 }""")

    /** Seven days before [DAY] at 60 social minutes each: the limit is 60 − 70 / 7 = 50. */
    private val lastWeek = (1L..7L).map { day(mapOf(INSTAGRAM to 40, TIKTOK to 20), date = DAY.minusDays(it)) }

    @Test
    fun metAtTheLimitAndNotAbove() {
        assertTrue(metric.isMet(day(mapOf(INSTAGRAM to 50, NOTES to 300)), lastWeek, goal))
        assertFalse(metric.isMet(day(mapOf(INSTAGRAM to 30, TIKTOK to 21)), lastWeek, goal))
    }

    @Test
    fun onlyTheSevenDaysBeforeCount() {
        val older = day(mapOf(INSTAGRAM to 600), date = DAY.minusDays(8))
        val later = day(mapOf(INSTAGRAM to 600), date = DAY.plusDays(1))

        assertFalse(metric.isMet(day(mapOf(INSTAGRAM to 51)), lastWeek + older + later, goal))
    }

    @Test
    fun averagesTheDaysThatHaveData() {
        val twoDays = listOf(
            day(mapOf(INSTAGRAM to 40), date = DAY.minusDays(1)),
            day(mapOf(INSTAGRAM to 80), date = DAY.minusDays(3))
        )

        assertTrue(metric.isMet(day(mapOf(INSTAGRAM to 50)), twoDays, goal))
    }

    @Test
    fun negativeWeeklyMinutesFail() {
        val bad = params("""{ "category": "social", "weeklyMinutes": -30 }""")

        assertFailsWith<IllegalArgumentException> { metric.isMet(day(), lastWeek, bad) }
    }

    @Test
    fun notMetWithoutHistory() {
        assertFalse(metric.isMet(day(), emptyList(), goal))
    }
}
