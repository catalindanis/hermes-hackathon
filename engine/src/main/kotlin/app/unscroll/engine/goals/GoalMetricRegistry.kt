package app.unscroll.engine.goals

import app.unscroll.engine.catalog.CategoryCatalog
import app.unscroll.engine.time.Clock

/** The one list of goal metrics. Adding a metric means adding its class to [create]. */
class GoalMetricRegistry(metrics: List<GoalMetric>) {
    private val byType: Map<String, GoalMetric> = metrics.associateBy { it.type }

    init {
        require(byType.size == metrics.size) { "Goal metric types must be unique" }
    }

    val types: Set<String> get() = byType.keys

    /** @throws IllegalArgumentException if no metric has [type], for example a template newer than the app. */
    fun get(type: String): GoalMetric = requireNotNull(byType[type]) {
        "Unknown goal metric type '$type'. Known types: ${byType.keys.sorted().joinToString()}"
    }

    companion object {
        fun create(categories: CategoryCatalog, clock: Clock) = GoalMetricRegistry(
            listOf(
                AppMaxMinutesMetric(),
                CategoryMaxMinutesMetric(categories),
                CurfewMetric(clock),
                ImproveVsLastWeekMetric(categories)
            )
        )
    }
}
