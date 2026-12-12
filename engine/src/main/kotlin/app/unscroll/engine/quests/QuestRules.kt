package app.unscroll.engine.quests

import app.unscroll.engine.catalog.Quest
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.SuggestionDone
import app.unscroll.engine.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * A quest's progress this week, ready to save as `QuestProgress(questId, weekStart, count)`.
 *
 * @property count steps done, at most [target].
 */
data class QuestStatus(val questId: String, val weekStart: LocalDate, val count: Int, val target: Int) {
    val completed: Boolean get() = count >= target
}

/** Weekly quest progress. Weeks start on Monday in the clock's time zone and every quest starts again at 0. */
class QuestRules(private val clock: Clock) {
    fun weekStart(): LocalDate =
        clock.now().atZone(clock.zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * One step is a suggestion in the quest's `suggestionIds` marked done, or an open that ended with its
     * `openOutcome`. Only this week's [done] and [opens] count.
     */
    fun progress(quests: List<Quest>, done: List<SuggestionDone>, opens: List<OpenEvent>): List<QuestStatus> {
        val weekStart = weekStart()
        fun Instant.isThisWeek(): Boolean {
            val date = atZone(clock.zone).toLocalDate()
            return date >= weekStart && date < weekStart.plusWeeks(1)
        }

        val doneThisWeek = done.filter { it.at.isThisWeek() }
        val opensThisWeek = opens.filter { it.at.isThisWeek() }

        return quests.map { quest ->
            val steps = doneThisWeek.count { it.suggestionId in quest.suggestionIds } +
                opensThisWeek.count { quest.openOutcome != null && it.outcome == quest.openOutcome }
            QuestStatus(quest.id, weekStart, minOf(steps, quest.weeklyTarget), quest.weeklyTarget)
        }
    }
}
