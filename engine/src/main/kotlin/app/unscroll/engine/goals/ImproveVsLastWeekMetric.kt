package app.unscroll.engine.goals

import app.unscroll.engine.catalog.CategoryCatalog
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.minutesIn
import kotlinx.serialization.json.JsonObject

/**
 * `{ "category": "social", "weeklyMinutes": 30 }`: the day's minutes in the category are at most the average
 * of the seven days before it, minus a seventh of `weeklyMinutes`. With no data for those days it is not met.
 */
class ImproveVsLastWeekMetric(private val categories: CategoryCatalog) : GoalMetric {
    override val type = TYPE

    override fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject): Boolean {
        val packages = GoalParams.categoryPackages(params, categories)
        val weeklyMinutes = GoalParams.int(params, "weeklyMinutes")
        require(weeklyMinutes >= 0) { "Goal param 'weeklyMinutes' must not be negative" }

        val weekBefore = history.filter { it.date >= day.date.minusDays(DAYS_PER_WEEK) && it.date < day.date }
        if (weekBefore.isEmpty()) return false

        val average = weekBefore.map { it.minutesIn(packages) }.average()
        return day.minutesIn(packages) <= average - weeklyMinutes.toDouble() / DAYS_PER_WEEK
    }

    companion object {
        const val TYPE = "improve_vs_last_week"
        private const val DAYS_PER_WEEK = 7L
    }
}
