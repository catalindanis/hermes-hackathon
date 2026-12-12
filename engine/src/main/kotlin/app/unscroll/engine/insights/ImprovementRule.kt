package app.unscroll.engine.insights

import app.unscroll.engine.model.DayUsage
import kotlin.math.roundToInt

/** Less time per day than last week. A week that went the other way produces nothing. */
class ImprovementRule(private val minDaysPerWeek: Int, private val minImprovementMinutes: Int) : InsightRule {
    override val id = ID

    override fun evaluate(data: WeekData): Insight? {
        if (data.days.size < minDaysPerWeek || data.previousDays.size < minDaysPerWeek) return null
        val before = data.previousDays.averageMinutes()
        val drop = before - data.days.averageMinutes()
        if (drop <= 0 || drop < minImprovementMinutes) return null

        return Insight(id, drop / before, mapOf(ARG_MINUTES_PER_DAY to drop.roundToInt()))
    }

    private fun List<DayUsage>.averageMinutes(): Double = map { it.appMinutes.values.sum() }.average()

    companion object {
        const val ID = "improvement_vs_last_week"
        const val ARG_MINUTES_PER_DAY = "minutesPerDay"
    }
}
