package app.unscroll.data.local

import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.data.local.model.BanditArm
import app.unscroll.data.local.model.DailySummary
import app.unscroll.data.local.model.InterventionRating
import app.unscroll.data.local.model.InterventionShow
import app.unscroll.data.local.model.QuestProgress
import app.unscroll.data.local.model.SuggestionDone
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.DayUsages
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The app's only door to the local database. It speaks engine and app types; callers take every [Instant]
 * from the injected [Clock]. Time ranges are half-open (from inclusive, to exclusive).
 */
class LocalRepository(private val db: UnscrollDatabase, private val clock: Clock) {
    suspend fun recordOpen(event: OpenEvent): Long = db.openEvents().insert(event.toEntity())

    suspend fun opensBetween(from: Instant, to: Instant): List<OpenEvent> =
        db.openEvents().between(from.toEpochMilli(), to.toEpochMilli()).map { it.toDomain() }

    fun observeOpensBetween(from: Instant, to: Instant): Flow<List<OpenEvent>> =
        db.openEvents().observeBetween(from.toEpochMilli(), to.toEpochMilli()).map { rows ->
            rows.map { it.toDomain() }
        }

    /** Inserts the session, or updates the saved one with the same (pkg, start). Returns its id. */
    suspend fun saveSession(session: Session): Long = db.sessions().upsert(session.toEntity())

    /** Sessions that overlap the range, running ones included. */
    suspend fun sessionsBetween(from: Instant, to: Instant): List<Session> =
        db.sessions().overlapping(from.toEpochMilli(), to.toEpochMilli()).map { it.toDomain() }

    fun observeSessionsBetween(from: Instant, to: Instant): Flow<List<Session>> =
        db.sessions().observeOverlapping(from.toEpochMilli(), to.toEpochMilli()).map { rows ->
            rows.map { it.toDomain() }
        }

    /** Usage of a local day (in the clock's zone), built from its sessions. A running session counts up to now. */
    suspend fun dayUsage(date: LocalDate): DayUsage {
        val (from, to) = dayRange(date)
        return DayUsages.forDate(date, sessionsBetween(from, to), clock.zone, clock.now())
    }

    /**
     * Re-emits when a session is written, not as time passes: combine it with a ticker for the live minutes of a
     * running session.
     */
    fun observeDayUsage(date: LocalDate): Flow<DayUsage> {
        val (from, to) = dayRange(date)
        return observeSessionsBetween(from, to).map { DayUsages.forDate(date, it, clock.zone, clock.now()) }
            .distinctUntilChanged()
    }

    suspend fun recordInterventionShow(show: InterventionShow): Long = db.interventionShows().insert(show.toEntity())

    suspend fun rateInterventionShow(id: Long, rating: InterventionRating?) =
        db.interventionShows().setRating(id, rating?.name)

    suspend fun markInterventionShowDismissed(id: Long) = db.interventionShows().setDismissed(id)

    suspend fun interventionShowsBetween(from: Instant, to: Instant): List<InterventionShow> =
        db.interventionShows().between(from.toEpochMilli(), to.toEpochMilli()).mapNotNull { it.toDomain() }

    suspend fun banditArms(interventionId: InterventionId): List<BanditArm> =
        db.banditArms().forIntervention(interventionId.name).mapNotNull { it.toDomain() }

    suspend fun allBanditArms(): List<BanditArm> = db.banditArms().all().mapNotNull { it.toDomain() }

    suspend fun saveBanditArms(arms: List<BanditArm>) = db.banditArms().upsertAll(arms.map { it.toEntity() })

    suspend fun recordSuggestionDone(done: SuggestionDone): Long = db.suggestionsDone().insert(done.toEntity())

    fun observeSuggestionsDoneBetween(from: Instant, to: Instant): Flow<List<SuggestionDone>> =
        db.suggestionsDone().observeBetween(from.toEpochMilli(), to.toEpochMilli()).map { rows ->
            rows.map { it.toDomain() }
        }

    suspend fun saveQuestProgress(progress: QuestProgress) = db.questProgress().upsert(progress.toEntity())

    fun observeQuestProgress(weekStart: LocalDate): Flow<List<QuestProgress>> =
        db.questProgress().observeWeek(weekStart.toEpochDay()).map { rows -> rows.map { it.toDomain() } }

    suspend fun saveDailySummary(summary: DailySummary) = db.dailySummaries().upsert(summary.toEntity())

    suspend fun dailySummary(date: LocalDate): DailySummary? = db.dailySummaries().get(date.toEpochDay())?.toDomain()

    /** Both dates inclusive. */
    fun observeDailySummaries(from: LocalDate, to: LocalDate): Flow<List<DailySummary>> =
        db.dailySummaries().observeBetween(from.toEpochDay(), to.toEpochDay()).map { rows ->
            rows.map { it.toDomain() }
        }

    /** Deletes all local usage history, learned bandit state included. Settings are kept. */
    suspend fun clearHistory() = withContext(Dispatchers.IO) { db.clearAllTables() }

    private fun dayRange(date: LocalDate): Pair<Instant, Instant> =
        date.atStartOfDay(clock.zone).toInstant() to date.plusDays(1).atStartOfDay(clock.zone).toInstant()
}
