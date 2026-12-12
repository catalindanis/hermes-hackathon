package app.unscroll.engine.insights

import app.unscroll.engine.config.InsightsConfig

/** The one list of insight rules. Its order breaks ties in strength. */
object InsightRuleRegistry {
    fun create(config: InsightsConfig): List<InsightRule> = listOf(
        LongestScrollTimeRule(config.minSessionsPerHour),
        MostOpenedDayRule(config.minOpens),
        ImprovementRule(config.minDaysPerWeek, config.minImprovementMinutes)
    )
}
