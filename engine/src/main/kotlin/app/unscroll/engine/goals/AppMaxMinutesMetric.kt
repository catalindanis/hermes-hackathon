package app.unscroll.engine.goals

import app.unscroll.engine.model.DayUsage
import kotlinx.serialization.json.JsonObject

/** `{ "package": "com.instagram.android", "maxMinutes": 60 }`: at most that many minutes in the app. */
class AppMaxMinutesMetric : GoalMetric {
    override val type = TYPE

    override fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject): Boolean {
        val pkg = GoalParams.string(params, "package")
        val maxMinutes = GoalParams.int(params, "maxMinutes")
        return (day.appMinutes[pkg] ?: 0) <= maxMinutes
    }

    companion object {
        const val TYPE = "app_max_minutes"
    }
}
