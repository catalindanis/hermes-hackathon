package app.unscroll.engine.goals

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class MinutesMetricsTest {
    private val app = AppMaxMinutesMetric()
    private val category = CategoryMaxMinutesMetric(CATEGORIES)
    private val appParams = params("""{ "package": "$INSTAGRAM", "maxMinutes": 60 }""")
    private val categoryParams = params("""{ "category": "social", "maxMinutes": 90 }""")

    @Test
    fun appMaxIsMetUpToTheLimit() {
        assertTrue(app.isMet(day(mapOf(INSTAGRAM to 60, TIKTOK to 500)), emptyList(), appParams))
        assertFalse(app.isMet(day(mapOf(INSTAGRAM to 61)), emptyList(), appParams))
    }

    @Test
    fun appMaxCountsAnUnusedAppAsZero() {
        assertTrue(app.isMet(day(mapOf(TIKTOK to 120)), emptyList(), appParams))
    }

    @Test
    fun categoryMaxAddsTheCategoryAppsAndNothingElse() {
        assertTrue(category.isMet(day(mapOf(INSTAGRAM to 50, TIKTOK to 40, NOTES to 300)), emptyList(), categoryParams))
        assertFalse(category.isMet(day(mapOf(INSTAGRAM to 50, TIKTOK to 41)), emptyList(), categoryParams))
    }

    @Test
    fun badParamsFailWithTheParamName() {
        val cases = mapOf(
            """{ "maxMinutes": 60 }""" to "package",
            """{ "package": "$INSTAGRAM" }""" to "maxMinutes",
            """{ "package": "$INSTAGRAM", "maxMinutes": "60" }""" to "maxMinutes",
            """{ "package": "$INSTAGRAM", "maxMinutes": 1.5 }""" to "maxMinutes"
        )

        cases.forEach { (json, name) ->
            val error = assertFailsWith<IllegalArgumentException> { app.isMet(day(), emptyList(), params(json)) }
            assertTrue(name in error.message.orEmpty(), json)
        }
    }

    @Test
    fun unknownCategoryFails() {
        val error = assertFailsWith<IllegalArgumentException> {
            category.isMet(day(), emptyList(), params("""{ "category": "games", "maxMinutes": 60 }"""))
        }

        assertEquals("Unknown category 'games'", error.message)
    }
}
