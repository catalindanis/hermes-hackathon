package app.unscroll.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** All local usage data. It never leaves the device (ADR 0004). */
@Database(
    entities = [
        OpenEventEntity::class,
        SessionEntity::class,
        InterventionShowEntity::class,
        BanditArmEntity::class,
        SuggestionDoneEntity::class,
        QuestProgressEntity::class,
        DailySummaryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class UnscrollDatabase : RoomDatabase() {
    abstract fun openEvents(): OpenEventDao

    abstract fun sessions(): SessionDao

    abstract fun interventionShows(): InterventionShowDao

    abstract fun banditArms(): BanditArmDao

    abstract fun suggestionsDone(): SuggestionDoneDao

    abstract fun questProgress(): QuestProgressDao

    abstract fun dailySummaries(): DailySummaryDao

    companion object {
        fun create(context: Context): UnscrollDatabase =
            Room.databaseBuilder(context, UnscrollDatabase::class.java, "unscroll.db")
                // Hackathon build: no migrations yet, a schema change wipes local history.
                .fallbackToDestructiveMigration()
                .build()
    }
}
