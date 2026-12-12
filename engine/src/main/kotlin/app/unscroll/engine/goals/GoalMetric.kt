package app.unscroll.engine.goals

import app.unscroll.engine.model.DayUsage
import kotlinx.serialization.json.JsonObject

/**
 * One kind of group goal, named by `goal_templates.metric_type`. It runs on the device, and only its answer
 * leaves it. Add it to [GoalMetricRegistry].
 */
interface GoalMetric {
    val type: String

    /**
     * Whether [day] met the goal.
     *
     * @param history earlier days, in any order. Metrics that compare with the past pick the days they need.
     * @param params the goal's `params` from the database.
     * @throws IllegalArgumentException if [params] are missing a value or hold one of the wrong type.
     */
    fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject): Boolean
}
