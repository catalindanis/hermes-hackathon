package app.unscroll.engine.insights

import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.config.InsightsConfig
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

class WeeklyReflectionTest {
    private val catalog = InsightCatalog(
        listOf(
            Experiment("general_a", "a"),
            Experiment("general_b", "b"),
            Experiment("scroll", "c", LongestScrollTimeRule.ID),
            Experiment("day", "d", MostOpenedDayRule.ID),
            Experiment("better", "e", ImprovementRule.ID)
        )
    )
    private val clock = FakeClock(at(day = 7, hour = 10))

    private fun reflection(config: AppConfig = AppConfig()) = WeeklyReflection(config, clock, catalog)

    /** All three rules fire: improvement 0.75, most-opened day about 0.57, longest scroll about 0.44. */
    private fun busyWeek(config: AppConfig = AppConfig()) = reflection(config).build(
        days = (0..6).map { usage(it, minutes = 20) } + (-7..-1).map { usage(it, minutes = 80) },
        sessions = List(6) { session(it, hour = 9, minutes = 10) } + List(2) { session(it, hour = 18, minutes = 40) },
        opens = (0..6).flatMap { opens(it, count = 1) } + opens(day = 2, count = 4),
        targetPackages = setOf(APP)
    )

    @Test
    fun keepsTheTwoStrongestInsightsInOrder() {
        val result = busyWeek()

        assertEquals(listOf(ImprovementRule.ID, MostOpenedDayRule.ID), result.insights.map { it.ruleId })
        assertEquals("better", result.experiment.id)
    }

    @Test
    fun theLimitComesFromConfig() {
        val result = busyWeek(AppConfig(insights = InsightsConfig(maxCount = 3)))

        assertEquals(3, result.insights.size)
    }

    @Test
    fun countsOnlyTheTargetAppsInSessionsOpensAndMinutes() {
        val result = reflection().build(
            // Would be a large improvement if the other app counted.
            days = (0..6).map { usage(it, minutes = 1, pkg = OTHER_APP) } +
                (-7..-1).map { usage(it, minutes = 90, pkg = OTHER_APP) },
            sessions = List(3) { session(day = 7, hour = 9, minutes = 50) } +
                List(3) { session(day = -1, hour = 11, minutes = 50) } +
                List(3) { session(day = 1, hour = 12, minutes = 50, pkg = OTHER_APP) } +
                session(day = 1, hour = 13, minutes = 1),
            opens = opens(day = 7, count = 20) + opens(day = -1, count = 20) + opens(1, count = 20, pkg = OTHER_APP),
            targetPackages = setOf(APP)
        )

        assertEquals(emptyList(), result.insights)
    }

    @Test
    fun leavesOutTodayAndDaysBeforeLastWeek() {
        val result = reflection().build(
            // Counting day 7 (today) or days -10..-8 would turn two equal weeks into an improvement.
            days = (-7..6).map { usage(it, minutes = 60) } + usage(7, minutes = 0) +
                (-10..-8).map { usage(it, minutes = 1000) },
            sessions = emptyList(),
            opens = emptyList(),
            targetPackages = setOf(APP)
        )

        assertEquals(emptyList(), result.insights)
    }

    @Test
    fun givesAGeneralExperimentWithoutHistory() {
        val result = reflection().build(emptyList(), emptyList(), emptyList(), setOf(APP))

        assertEquals(emptyList(), result.insights)
        assertTrue(result.experiment.insightId == null)
    }

    @Test
    fun theExperimentStaysForAWeekAndThenChanges() {
        fun experiment() = reflection().build(emptyList(), emptyList(), emptyList(), setOf(APP)).experiment

        val monday = experiment()
        clock.advance(Duration.ofDays(6))
        assertEquals(monday, experiment())
        clock.advance(Duration.ofDays(1))
        assertNotEquals(monday, experiment())
    }
}
