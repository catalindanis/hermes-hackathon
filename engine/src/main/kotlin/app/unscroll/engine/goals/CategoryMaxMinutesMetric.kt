package app.unscroll.engine.goals

import app.unscroll.engine.catalog.CategoryCatalog
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.minutesIn
import kotlinx.serialization.json.JsonObject

/** `{ "category": "social", "maxMinutes": 180 }`: at most that many minutes in the category's apps together. */
class CategoryMaxMinutesMetric(private val categories: CategoryCatalog) : GoalMetric {
    override val type = TYPE

    override fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject): Boolean {
        val packages = GoalParams.categoryPackages(params, categories)
        val maxMinutes = GoalParams.int(params, "maxMinutes")
        return day.minutesIn(packages) <= maxMinutes
    }

    companion object {
        const val TYPE = "category_max_minutes"
    }
}
