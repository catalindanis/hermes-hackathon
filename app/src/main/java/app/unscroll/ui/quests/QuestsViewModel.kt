package app.unscroll.ui.quests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.data.local.Settings
import app.unscroll.data.local.model.QuestProgress
import app.unscroll.engine.catalog.Quest
import app.unscroll.engine.catalog.Suggestion
import app.unscroll.engine.model.SuggestionDone
import app.unscroll.engine.quests.QuestRules
import app.unscroll.engine.quests.SuggestionOrder
import app.unscroll.engine.time.Clock
import app.unscroll.ui.onboarding.Hobby
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** [titleKey] is a catalog string key. */
data class QuestItem(val id: String, val titleKey: String, val count: Int, val target: Int) {
    val completed: Boolean get() = count >= target
}

/** [hobby] is set on the hobby step, so its title can name it. */
data class SuggestionItem(val id: String, val titleKey: String, val doneToday: Boolean, val hobby: Hobby? = null)

/** The "quest complete" screen after a suggestion is done: the day, and the quest it counted toward, if any. */
data class Celebration(val date: LocalDate, val suggestionId: String, val quest: QuestItem?)

data class QuestsUiState(
    val isLoading: Boolean = true,
    val quests: List<QuestItem> = emptyList(),
    val suggestions: List<SuggestionItem> = emptyList(),
    val saveFailed: Boolean = false,
    val celebration: Celebration? = null
)

/** What the database holds for [date] and its week. */
private data class DayData(val date: LocalDate, val progress: List<QuestProgress>, val done: List<SuggestionDone>)

@OptIn(ExperimentalCoroutinesApi::class)
class QuestsViewModel(
    private val quests: List<Quest>,
    private val suggestions: List<Suggestion>,
    private val data: QuestsData,
    settings: Flow<Settings>,
    private val clock: Clock
) : ViewModel() {
    private val rules = QuestRules(clock)
    private val date = MutableStateFlow(today())
    private val saveFailed = MutableStateFlow(false)
    private val justDone = MutableStateFlow<String?>(null)
    private val doneLock = Mutex()

    val uiState: StateFlow<QuestsUiState> =
        combine(
            date.flatMapLatest(::observeDay),
            settings.map { it.hobby }.distinctUntilChanged(),
            saveFailed,
            justDone,
            ::toUiState
        ).stateIn(viewModelScope, SharingStarted.Lazily, QuestsUiState())

    /** Call when the screen comes to the front: the day or the week may have changed. */
    fun refresh() {
        date.value = today()
    }

    /** Records the suggestion, at most once per local day. */
    fun markDone(suggestionId: String) {
        refresh()
        viewModelScope.launch {
            // One at a time, so a double tap can't record it twice.
            doneLock.withLock {
                save {
                    val now = clock.now()
                    val day = today()
                    val doneToday = data.observeDone(startOf(day), startOf(day.plusDays(1))).first()
                    if (doneToday.none { it.suggestionId == suggestionId }) {
                        data.recordDone(SuggestionDone(suggestionId, now))
                        justDone.value = suggestionId
                    }
                }
            }
        }
    }

    /** Closes the "quest complete" screen. */
    fun dismissCelebration() {
        justDone.value = null
    }

    /** Computes this week's progress, saves it, and reads back what is saved. */
    private fun observeDay(day: LocalDate): Flow<DayData> {
        val weekStart = rules.weekStart()
        val from = startOf(weekStart)
        val to = startOf(weekStart.plusWeeks(1))
        val done = data.observeDone(from, to)
        val saved = combine(done, data.observeOpens(from, to)) { completions, opens ->
            rules.progress(quests, completions, opens)
        }.distinctUntilChanged().onEach { statuses ->
            save { statuses.forEach { data.saveProgress(QuestProgress(it.questId, it.weekStart, it.count)) } }
        }
        return combine(saved, data.observeProgress(weekStart), done) { _, progress, completions ->
            DayData(day, progress, completions)
        }
    }

    private fun toUiState(day: DayData, hobbyId: String?, failed: Boolean, done: String?): QuestsUiState {
        val counts = day.progress.associate { it.questId to it.count }
        val doneToday = day.done.filter { it.at.atZone(clock.zone).toLocalDate() == day.date }
            .map { it.suggestionId }
            .toSet()
        val hobby = Hobby.entries.firstOrNull { it.id == hobbyId }
        val items = quests.map {
            QuestItem(it.id, it.titleKey, minOf(counts[it.id] ?: 0, it.weeklyTarget), it.weeklyTarget)
        }
        return QuestsUiState(
            isLoading = false,
            quests = items,
            celebration = done?.let { id ->
                val quest = quests.indexOfFirst { id in it.suggestionIds }
                Celebration(day.date, id, items.getOrNull(quest))
            },
            suggestions = SuggestionOrder.forHobby(suggestions, hobbyId).map {
                SuggestionItem(it.id, it.titleKey, it.id in doneToday, hobby.takeIf { _ -> it.id == HOBBY_STEP })
            },
            saveFailed = failed
        )
    }

    /** A failed write shows a message instead of closing the app. */
    private suspend fun save(write: suspend () -> Unit) {
        try {
            write()
            saveFailed.value = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            saveFailed.value = true
        }
    }

    private fun today(): LocalDate = clock.now().atZone(clock.zone).toLocalDate()

    private fun startOf(day: LocalDate) = day.atStartOfDay(clock.zone).toInstant()

    private companion object {
        const val HOBBY_STEP = "hobby_step"
    }
}

fun questsViewModelFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        QuestsViewModel(
            quests = container.questCatalog.quests,
            suggestions = container.suggestionCatalog.suggestions,
            data = LocalQuestsData(container.localRepository),
            settings = container.settingsStore.settings,
            clock = container.clock
        )
    }
}
