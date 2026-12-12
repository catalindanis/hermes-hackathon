package app.unscroll.engine.insights

import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import java.time.ZoneId

/**
 * Something worth telling the person about their week. It holds no text: the app renders it from
 * [ruleId] and [args].
 *
 * @property strength 0..1, used to rank insights against each other.
 */
data class Insight(val ruleId: String, val strength: Double, val args: Map<String, Int>)

/**
 * What a rule may look at. It is already cut to the target apps and to the right days, and it stays on
 * the device.
 *
 * @property days this week's days that have data.
 * @property previousDays last week's days that have data.
 * @property sessions this week's sessions.
 * @property opens this week's opens.
 */
data class WeekData(
    val days: List<DayUsage>,
    val previousDays: List<DayUsage>,
    val sessions: List<Session>,
    val opens: List<OpenEvent>,
    val zone: ZoneId
)

/** One kind of insight. Add it to [InsightRuleRegistry]. */
interface InsightRule {
    val id: String

    /** Returns null when there is too little data or nothing stands out. */
    fun evaluate(data: WeekData): Insight?
}
