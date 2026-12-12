package app.unscroll.engine.insights

import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.Clock
import java.time.Instant
import java.time.LocalDate

/** The weekly reflection: the strongest insights and one experiment. */
data class Reflection(val insights: List<Insight>, val experiment: Experiment)

class WeeklyReflection(
    private val config: AppConfig,
    private val clock: Clock,
    private val catalog: InsightCatalog,
    private val rules: List<InsightRule> = InsightRuleRegistry.create(config.insights)
) {
    /**
     * Compares the seven full days before today with the seven before those. Today is left out, because a
     * day that is not over would look like an improvement.
     *
     * Pass at least 14 days of history. Only the apps in [targetPackages] count.
     */
    fun build(
        days: List<DayUsage>,
        sessions: List<Session>,
        opens: List<OpenEvent>,
        targetPackages: Set<String>
    ): Reflection {
        val zone = clock.zone
        val today = clock.now().atZone(zone).toLocalDate()
        val weekStart = today.minusDays(DAYS_PER_WEEK)
        val previousStart = weekStart.minusDays(DAYS_PER_WEEK)

        fun LocalDate.isThisWeek() = this >= weekStart && this < today

        fun Instant.isThisWeek() = atZone(zone).toLocalDate().isThisWeek()

        val targetDays = days.map { day -> day.copy(appMinutes = day.appMinutes.filterKeys { it in targetPackages }) }
        val data = WeekData(
            days = targetDays.filter { it.date.isThisWeek() },
            previousDays = targetDays.filter { it.date >= previousStart && it.date < weekStart },
            sessions = sessions.filter { it.pkg in targetPackages && it.start.isThisWeek() },
            opens = opens.filter { it.pkg in targetPackages && it.at.isThisWeek() },
            zone = zone
        )
        val insights = rules.mapNotNull { it.evaluate(data) }
            .sortedByDescending { it.strength }
            .take(config.insights.maxCount)

        return Reflection(insights, experimentFor(insights.firstOrNull(), today))
    }

    /**
     * Rotates on Mondays among the experiments that fit. It also changes on another day if the strongest
     * insight does, so whoever lets the person try an experiment has to save which one it was.
     */
    private fun experimentFor(strongest: Insight?, today: LocalDate): Experiment {
        val matching = catalog.experiments.filter { strongest != null && it.insightId == strongest.ruleId }
        val candidates = matching.ifEmpty { catalog.experiments.filter { it.insightId == null } }
        // Day 0 of the epoch was a Thursday; the shift makes the week number change on Mondays.
        val week = Math.floorDiv(today.toEpochDay() + 3, DAYS_PER_WEEK)
        return candidates[Math.floorMod(week, candidates.size.toLong()).toInt()]
    }

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}
