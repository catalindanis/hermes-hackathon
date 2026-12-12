package app.unscroll.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// Times are epoch millis from the injected Clock, dates are LocalDate.toEpochDay() and enums are stored by name.
// The mappers in data/local/Mappers.kt convert to and from the engine and app types.

@Entity(tableName = "open_events", indices = [Index("at")])
data class OpenEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val at: Long,
    val outcome: String
)

/** Unique on (pkg, startAt): the SessionTracker saves changed sessions by that key. */
@Entity(tableName = "sessions", indices = [Index(value = ["pkg", "startAt"], unique = true), Index("startAt")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val startAt: Long,
    /** Null while the session is still running. */
    val endAt: Long?
)

@Entity(tableName = "intervention_shows", indices = [Index("at")])
data class InterventionShowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val interventionId: String,
    val variantId: String,
    val at: Long,
    val dismissed: Boolean,
    val rating: String?
)

@Entity(tableName = "bandit_arms", primaryKeys = ["interventionId", "variantId"])
data class BanditArmEntity(val interventionId: String, val variantId: String, val alpha: Double, val beta: Double)

@Entity(tableName = "suggestions_done", indices = [Index("at")])
data class SuggestionDoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val suggestionId: String,
    val at: Long
)

@Entity(tableName = "quest_progress", primaryKeys = ["questId", "weekStart"])
data class QuestProgressEntity(val questId: String, val weekStart: Long, val count: Int)

@Entity(tableName = "daily_summaries")
data class DailySummaryEntity(
    @PrimaryKey val date: Long,
    /** JSON object of package name to minutes. */
    val appMinutesJson: String,
    val intentionalOpens: Int,
    val totalOpens: Int
)
