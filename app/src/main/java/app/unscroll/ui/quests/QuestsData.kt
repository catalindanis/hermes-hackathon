package app.unscroll.ui.quests

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.model.QuestProgress
import app.unscroll.data.local.model.SuggestionDone as LocalSuggestionDone
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.SuggestionDone
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The local data the quests screen reads and writes. Time ranges are half-open. */
interface QuestsData {
    fun observeDone(from: Instant, to: Instant): Flow<List<SuggestionDone>>

    fun observeOpens(from: Instant, to: Instant): Flow<List<OpenEvent>>

    fun observeProgress(weekStart: LocalDate): Flow<List<QuestProgress>>

    suspend fun saveProgress(progress: QuestProgress)

    suspend fun recordDone(done: SuggestionDone)
}

class LocalQuestsData(private val repository: LocalRepository) : QuestsData {
    override fun observeDone(from: Instant, to: Instant): Flow<List<SuggestionDone>> =
        repository.observeSuggestionsDoneBetween(from, to).map { rows ->
            rows.map { SuggestionDone(it.suggestionId, it.at, it.id) }
        }

    override fun observeOpens(from: Instant, to: Instant) = repository.observeOpensBetween(from, to)

    override fun observeProgress(weekStart: LocalDate) = repository.observeQuestProgress(weekStart)

    override suspend fun saveProgress(progress: QuestProgress) = repository.saveQuestProgress(progress)

    override suspend fun recordDone(done: SuggestionDone) {
        repository.recordSuggestionDone(LocalSuggestionDone(done.suggestionId, done.at))
    }
}
