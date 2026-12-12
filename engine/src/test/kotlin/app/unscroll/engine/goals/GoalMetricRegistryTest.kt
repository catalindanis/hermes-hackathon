package app.unscroll.engine.goals

import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.time.FakeClock
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import org.junit.Test

class GoalMetricRegistryTest {
    private val registry = GoalMetricRegistry.create(CATEGORIES, FakeClock())

    @Test
    fun knowsTheFourV1Types() {
        val types = listOf("app_max_minutes", "category_max_minutes", "curfew", "improve_vs_last_week")

        assertEquals(types.toSet(), registry.types)
        types.forEach { assertEquals(it, registry.get(it).type) }
    }

    @Test
    fun unknownTypeFailsWithAClearMessage() {
        val error = assertFailsWith<IllegalArgumentException> { registry.get("steps_per_day") }

        assertTrue("steps_per_day" in error.message.orEmpty())
        assertTrue("curfew" in error.message.orEmpty())
    }

    @Test
    fun rejectsTwoMetricsWithTheSameType() {
        assertFailsWith<IllegalArgumentException> {
            GoalMetricRegistry(listOf(AppMaxMinutesMetric(), AppMaxMinutesMetric()))
        }
    }

    @Test
    fun aNewMetricOnlyNeedsItsClassAndARegistration() {
        val alwaysMet = object : GoalMetric {
            override val type = "always"

            override fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject) = true
        }

        assertTrue(GoalMetricRegistry(listOf(alwaysMet)).get("always").isMet(day(), emptyList(), params("{}")))
    }
}
