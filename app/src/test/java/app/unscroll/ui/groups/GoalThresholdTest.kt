package app.unscroll.ui.groups

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class GoalThresholdTest {
    private fun read(metricType: String?, params: String) =
        goalThreshold(metricType, Json.parseToJsonElement(params).jsonObject)

    @Test
    fun readsTheParamsOfEverySeededTemplate() {
        assertEquals(
            GoalThreshold.AppMinutes("com.instagram.android", 60),
            read("app_max_minutes", """{"package":"com.instagram.android","maxMinutes":60}""")
        )
        assertEquals(
            GoalThreshold.Curfew("23:00", "05:00"),
            read("curfew", """{"from":"23:00","to":"05:00"}""")
        )
        assertEquals(
            GoalThreshold.CategoryMinutes("social", 180),
            read("category_max_minutes", """{"category":"social","maxMinutes":180}""")
        )
        assertEquals(
            GoalThreshold.LessThanLastWeek(30),
            read("improve_vs_last_week", """{"category":"social","weeklyMinutes":30}""")
        )
    }

    @Test
    fun anUnknownMetricOrMissingParamsGiveNothing() {
        assertNull(read("steps_per_day", """{"steps":1000}"""))
        assertNull(read(null, "{}"))
        assertNull(read("app_max_minutes", """{"package":"com.instagram.android"}"""))
    }
}
