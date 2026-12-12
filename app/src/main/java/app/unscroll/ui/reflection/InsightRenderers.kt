package app.unscroll.ui.reflection

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.engine.insights.ImprovementRule
import app.unscroll.engine.insights.LongestScrollTimeRule
import app.unscroll.engine.insights.MostOpenedDayRule

/** Turns an insight's args into its sentence, or null when an arg is missing. */
typealias InsightRenderer = @Composable (Map<String, Int>) -> String?

/** One renderer per rule in `InsightRuleRegistry`. An insight without one is not shown. */
object InsightRenderers {
    val byRuleId: Map<String, InsightRenderer> = mapOf(
        LongestScrollTimeRule.ID to { args ->
            args[LongestScrollTimeRule.ARG_HOUR]?.let { stringResource(R.string.insight_longest_scroll_time, it) }
        },
        MostOpenedDayRule.ID to { args ->
            val weekdays = stringArrayResource(R.array.weekdays)
            args[MostOpenedDayRule.ARG_DAY_OF_WEEK]
                ?.let { weekdays.getOrNull(it - 1) }
                ?.let { stringResource(R.string.insight_most_opened_day, it) }
        },
        ImprovementRule.ID to { args ->
            args[ImprovementRule.ARG_MINUTES_PER_DAY]?.let {
                pluralStringResource(R.plurals.insight_less_per_day, it, it)
            }
        }
    )
}
