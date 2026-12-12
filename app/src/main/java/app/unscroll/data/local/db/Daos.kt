package app.unscroll.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Time ranges are half-open: from inclusive, to exclusive.

@Dao
interface OpenEventDao {
    @Insert
    suspend fun insert(event: OpenEventEntity): Long

    @Insert
    suspend fun insertAll(events: List<OpenEventEntity>)

    @Query("UPDATE open_events SET outcome = :outcome WHERE id = :id")
    suspend fun setOutcome(id: Long, outcome: String)

    @Query("SELECT EXISTS(SELECT 1 FROM open_events WHERE pkg = :pkg AND at = :at)")
    suspend fun exists(pkg: String, at: Long): Boolean

    @Query("SELECT * FROM open_events WHERE at >= :from AND at < :to ORDER BY at")
    suspend fun between(from: Long, to: Long): List<OpenEventEntity>

    @Query("SELECT * FROM open_events WHERE at >= :from AND at < :to ORDER BY at")
    fun observeBetween(from: Long, to: Long): Flow<List<OpenEventEntity>>
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions WHERE pkg = :pkg AND startAt = :startAt")
    suspend fun find(pkg: String, startAt: Long): SessionEntity?

    /** Inserts the session or updates the one with the same (pkg, startAt). Returns its id. */
    @Transaction
    suspend fun upsert(session: SessionEntity): Long {
        val existing = find(session.pkg, session.startAt) ?: return insert(session.copy(id = 0))
        update(session.copy(id = existing.id))
        return existing.id
    }

    @Query("SELECT * FROM sessions WHERE endAt IS NULL ORDER BY startAt")
    suspend fun running(): List<SessionEntity>

    @Query("SELECT MIN(startAt) FROM sessions")
    suspend fun earliestStart(): Long?

    /** Sessions that overlap the range, running ones included. */
    @Query("SELECT * FROM sessions WHERE startAt < :to AND (endAt IS NULL OR endAt > :from) ORDER BY startAt")
    suspend fun overlapping(from: Long, to: Long): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE startAt < :to AND (endAt IS NULL OR endAt > :from) ORDER BY startAt")
    fun observeOverlapping(from: Long, to: Long): Flow<List<SessionEntity>>
}

@Dao
interface InterventionShowDao {
    @Insert
    suspend fun insert(show: InterventionShowEntity): Long

    @Query("UPDATE intervention_shows SET rating = :rating WHERE id = :id")
    suspend fun setRating(id: Long, rating: String?)

    @Query("UPDATE intervention_shows SET dismissed = 1 WHERE id = :id")
    suspend fun setDismissed(id: Long)

    @Query("SELECT * FROM intervention_shows WHERE at >= :from AND at < :to ORDER BY at")
    suspend fun between(from: Long, to: Long): List<InterventionShowEntity>
}

@Dao
interface BanditArmDao {
    @Upsert
    suspend fun upsertAll(arms: List<BanditArmEntity>)

    @Query("SELECT * FROM bandit_arms WHERE interventionId = :interventionId ORDER BY variantId")
    suspend fun forIntervention(interventionId: String): List<BanditArmEntity>

    @Query("SELECT * FROM bandit_arms ORDER BY interventionId, variantId")
    suspend fun all(): List<BanditArmEntity>
}

@Dao
interface SuggestionDoneDao {
    @Insert
    suspend fun insert(done: SuggestionDoneEntity): Long

    @Query("SELECT * FROM suggestions_done WHERE at >= :from AND at < :to ORDER BY at")
    fun observeBetween(from: Long, to: Long): Flow<List<SuggestionDoneEntity>>
}

@Dao
interface QuestProgressDao {
    @Upsert
    suspend fun upsert(progress: QuestProgressEntity)

    @Query("SELECT * FROM quest_progress WHERE weekStart = :weekStart ORDER BY questId")
    fun observeWeek(weekStart: Long): Flow<List<QuestProgressEntity>>
}

@Dao
interface DailySummaryDao {
    @Upsert
    suspend fun upsert(summary: DailySummaryEntity)

    @Query("SELECT * FROM daily_summaries WHERE date = :date")
    suspend fun get(date: Long): DailySummaryEntity?

    @Query("SELECT MAX(date) FROM daily_summaries")
    suspend fun latestDate(): Long?

    /** Both dates inclusive. */
    @Query("SELECT * FROM daily_summaries WHERE date >= :fromDate AND date <= :toDate ORDER BY date")
    fun observeBetween(fromDate: Long, toDate: Long): Flow<List<DailySummaryEntity>>
}
