package app.unscroll.data.local

import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.DayUsages
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** What the screens read about past use. Everything stays on the phone. */
interface UsageHistory {
    /** Sessions that overlap the range, running ones included. */
    fun sessions(from: Instant, to: Instant): Flow<List<Session>>

    /** Opens from [from] up to, but not including, [to]. */
    fun opens(from: Instant, to: Instant): Flow<List<OpenEvent>>

    /** Both dates inclusive. */
    fun dailySummaries(from: LocalDate, to: LocalDate): Flow<List<DailySummary>>
}

class LocalUsageHistory(private val local: LocalRepository) : UsageHistory {
    override fun sessions(from: Instant, to: Instant) = local.observeSessionsBetween(from, to)

    override fun opens(from: Instant, to: Instant) = local.observeOpensBetween(from, to)

    override fun dailySummaries(from: LocalDate, to: LocalDate) = local.observeDailySummaries(from, to)
}

/**
 * The days from [from] to [to], both inclusive, that have sessions or a saved summary. Other days are left
 * out: a day without data would otherwise look like a day with no time in the apps.
 */
fun recordedDays(
    from: LocalDate,
    to: LocalDate,
    sessions: List<Session>,
    summaries: List<DailySummary>,
    clock: Clock
): List<DayUsage> {
    val summaryByDate = summaries.associateBy { it.date }
    val now = clock.now()
    return generateSequence(from) { it.plusDays(1) }
        .takeWhile { it <= to }
        .mapNotNull { date ->
            DayUsages.forDate(date, sessions, clock.zone, now).takeIf { it.activeIntervals.isNotEmpty() }
                ?: summaryByDate[date]?.let { DayUsage(date, it.appMinutes, emptyList()) }
        }
        .toList()
}
