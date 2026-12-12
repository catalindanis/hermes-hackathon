package app.unscroll.sensing

import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.model.DayUsages
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pure rules for the per-day summary sensing writes at day rollover. */
object DailySummaries {
    /** Minutes per app (as in `DayUsages.forDate`) and the opens that fall on [date] in [zone]. */
    fun build(
        date: LocalDate,
        sessions: List<Session>,
        opens: List<OpenEvent>,
        zone: ZoneId,
        now: Instant
    ): DailySummary {
        val dayOpens = opens.filter { it.at.atZone(zone).toLocalDate() == date }
        return DailySummary(
            date = date,
            appMinutes = DayUsages.forDate(date, sessions, zone, now).appMinutes,
            intentionalOpens = dayOpens.count { it.outcome == OpenOutcome.INTENTIONAL },
            totalOpens = dayOpens.size
        )
    }

    /**
     * The full days that still need a summary: from the day after [latestSummary] (or from [earliestData] when
     * there is no summary yet) up to the day before [today]. Empty when there is no data.
     */
    fun missingDays(latestSummary: LocalDate?, earliestData: LocalDate?, today: LocalDate): List<LocalDate> {
        val first = latestSummary?.plusDays(1) ?: earliestData ?: return emptyList()
        return generateSequence(first) { it.plusDays(1) }.takeWhile { it < today }.toList()
    }
}
