package app.unscroll.engine.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Builds a [DayUsage] from the recorded sessions, so it works for today and for backfilled days alike. */
object DayUsages {
    /**
     * Cuts each session to the local [date] in [zone]. A running session (null end) counts up to [now].
     * Minutes per app are rounded down; the active intervals are the cut sessions, sorted by start.
     */
    fun forDate(date: LocalDate, sessions: List<Session>, zone: ZoneId, now: Instant): DayUsage {
        val dayStart = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        val cut = sessions.mapNotNull { session ->
            val start = maxOf(session.start, dayStart)
            val end = minOf(session.end ?: now, dayEnd)
            if (end.isAfter(start)) Triple(session.pkg, start, end) else null
        }.sortedBy { it.second }

        val appMinutes = cut.groupBy({ it.first }, { Duration.between(it.second, it.third) })
            .mapValues { (_, durations) -> durations.fold(Duration.ZERO, Duration::plus).toMinutes().toInt() }
        return DayUsage(date, appMinutes, cut.map { it.second to it.third })
    }
}
