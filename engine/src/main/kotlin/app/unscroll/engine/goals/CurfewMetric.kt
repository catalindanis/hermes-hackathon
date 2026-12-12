package app.unscroll.engine.goals

import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.time.Clock
import java.time.Instant
import java.time.LocalTime
import kotlinx.serialization.json.JsonObject

/**
 * `{ "from": "23:00", "to": "05:00" }`: no active interval overlaps the window on that calendar day.
 *
 * A window that crosses midnight is checked inside the day itself: 00:00 to `to` and `from` to 24:00. So a day
 * is final right after its midnight, and the early hours of a night count for the next day.
 */
class CurfewMetric(private val clock: Clock) : GoalMetric {
    override val type = TYPE

    override fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject): Boolean {
        val from = GoalParams.time(params, "from")
        val to = GoalParams.time(params, "to")
        require(from != to) { "Goal params 'from' and 'to' must differ" }

        val windows = windows(day, from, to)
        return day.activeIntervals.none { (start, end) ->
            windows.any { (windowStart, windowEnd) -> start < windowEnd && end > windowStart }
        }
    }

    private fun windows(day: DayUsage, from: LocalTime, to: LocalTime): List<Pair<Instant, Instant>> {
        val zone = clock.zone
        fun at(time: LocalTime) = day.date.atTime(time).atZone(zone).toInstant()
        val dayStart = day.date.atStartOfDay(zone).toInstant()
        val dayEnd = day.date.plusDays(1).atStartOfDay(zone).toInstant()

        val windows = if (from < to) listOf(at(from) to at(to)) else listOf(dayStart to at(to), at(from) to dayEnd)
        // "to": "00:00" leaves an empty morning window, which must not catch a night that started the day before.
        return windows.filter { (start, end) -> start < end }
    }

    companion object {
        const val TYPE = "curfew"
    }
}
