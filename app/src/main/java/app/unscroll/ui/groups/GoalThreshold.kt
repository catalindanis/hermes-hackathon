package app.unscroll.ui.groups

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What a day has to look like for a goal, read from the template's (or goal's) params. */
sealed interface GoalThreshold {
    data class AppMinutes(val packageName: String, val minutes: Int) : GoalThreshold
    data class CategoryMinutes(val category: String, val minutes: Int) : GoalThreshold
    data class Curfew(val from: String, val to: String) : GoalThreshold
    data class LessThanLastWeek(val minutes: Int) : GoalThreshold
}

/** One entry per goal metric type: a new metric adds its line here. */
private val THRESHOLDS: Map<String, (JsonObject) -> GoalThreshold?> = mapOf(
    "app_max_minutes" to { params ->
        both(params.text("package"), params.number("maxMinutes"), GoalThreshold::AppMinutes)
    },
    "category_max_minutes" to { params ->
        both(params.text("category"), params.number("maxMinutes"), GoalThreshold::CategoryMinutes)
    },
    "curfew" to { params -> both(params.text("from"), params.text("to"), GoalThreshold::Curfew) },
    "improve_vs_last_week" to { params -> params.number("weeklyMinutes")?.let(GoalThreshold::LessThanLastWeek) }
)

/** Null for a metric type this version doesn't know, or params it can't read: the screen then leaves the line out. */
fun goalThreshold(metricType: String?, params: JsonObject): GoalThreshold? = THRESHOLDS[metricType]?.invoke(params)

private fun <A, B> both(first: A?, second: B?, make: (A, B) -> GoalThreshold): GoalThreshold? =
    if (first == null || second == null) null else make(first, second)

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.number(key: String): Int? = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
