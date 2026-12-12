package app.unscroll.engine.plan

import app.unscroll.engine.config.PlanConfig
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

class PlanScheduleTest {
    private val install = LocalDate.of(2026, 3, 2)
    private val plan = PlanConfig()

    private fun weekAfter(days: Long) = PlanSchedule.week(install, install.plusDays(days))

    @Test
    fun weekChangesEverySevenDays() {
        assertEquals(1, weekAfter(0))
        assertEquals(1, weekAfter(6))
        assertEquals(2, weekAfter(7))
        assertEquals(2, weekAfter(13))
        assertEquals(3, weekAfter(14))
        assertEquals(8, weekAfter(55))
        assertEquals(9, weekAfter(56))
    }

    @Test
    fun aDayBeforeInstallIsWeekOne() {
        assertEquals(1, weekAfter(-10))
    }

    @Test
    fun rampStartsAfterObservationAndReachesOne() {
        assertEquals(0.0, PlanSchedule.rampMultiplier(1, plan))
        assertEquals(0.2, PlanSchedule.rampMultiplier(2, plan), 1e-9)
        assertEquals(0.6, PlanSchedule.rampMultiplier(5, plan), 1e-9)
        assertEquals(1.0, PlanSchedule.rampMultiplier(8, plan))
        assertEquals(1.0, PlanSchedule.rampMultiplier(12, plan))
    }

    @Test
    fun aLongerObservationDelaysTheRamp() {
        val longer = plan.copy(observationDays = 10)

        assertEquals(0.0, PlanSchedule.rampMultiplier(2, longer))
        assertEquals(0.2, PlanSchedule.rampMultiplier(3, longer), 1e-9)
    }

    @Test
    fun noObservationStartsTheRampInWeekOne() {
        assertEquals(0.2, PlanSchedule.rampMultiplier(1, plan.copy(observationDays = 0)), 1e-9)
    }

    @Test
    fun aPlanShorterThanTheObservationStillObservesFirst() {
        val short = plan.copy(weeks = 1)

        assertEquals(0.0, PlanSchedule.rampMultiplier(1, short))
        assertEquals(1.0, PlanSchedule.rampMultiplier(2, short))
    }
}
