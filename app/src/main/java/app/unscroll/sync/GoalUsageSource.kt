package app.unscroll.sync

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.recordedDays as recordedDaysOf
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** What the evaluation reads about past use. It never leaves the phone. */
interface GoalUsageSource {
    /**
     * The days from [from] to [to], both inclusive, that have sessions or a saved daily summary. A day without data is
     * left out, so it is not mistaken for a day with no time in the apps.
     */
    suspend fun recordedDays(from: LocalDate, to: LocalDate): List<DayUsage>
}

class LocalGoalUsageSource(private val local: LocalRepository, private val clock: Clock) : GoalUsageSource {
    override suspend fun recordedDays(from: LocalDate, to: LocalDate): List<DayUsage> {
        val start = from.atStartOfDay(clock.zone).toInstant()
        val end = to.plusDays(1).atStartOfDay(clock.zone).toInstant()
        val sessions = local.sessionsBetween(start, end)
        val summaries = local.observeDailySummaries(from, to).first()
        return recordedDaysOf(from, to, sessions, summaries, clock)
    }
}
