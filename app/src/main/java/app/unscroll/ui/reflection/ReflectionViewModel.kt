package app.unscroll.ui.reflection

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.data.local.LocalUsageHistory
import app.unscroll.data.local.Settings
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.local.TriedExperiment
import app.unscroll.data.local.UsageHistory
import app.unscroll.data.local.recordedDays
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.insights.Experiment
import app.unscroll.engine.insights.Insight
import app.unscroll.engine.insights.InsightCatalog
import app.unscroll.engine.insights.WeeklyReflection
import app.unscroll.engine.quests.QuestRules
import app.unscroll.engine.time.Clock
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReflectionUiState(
    val isLoading: Boolean = true,
    /** Strongest first; empty while there is too little to say. */
    val insights: List<Insight> = emptyList(),
    val experiment: Experiment? = null,
    /** The person chose [experiment] this week. */
    val isTrying: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReflectionViewModel(
    private val history: UsageHistory,
    private val settings: SettingsStore,
    private val clock: Clock,
    config: AppConfig,
    private val catalog: InsightCatalog,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val onReadError: (Throwable) -> Unit = {}
) : ViewModel() {
    private val reflection = WeeklyReflection(config, clock, catalog)
    private val weeks = QuestRules(clock)
    private val refreshes = MutableStateFlow(0)
    private val saveFailed = MutableStateFlow(false)

    private val content = combine(settings.settings, refreshes) { current, _ -> current }.flatMapLatest(::observe)

    val uiState: StateFlow<ReflectionUiState> =
        combine(content, saveFailed) { state, failed -> state.copy(saveFailed = failed) }
            .stateIn(viewModelScope, SharingStarted.Lazily, ReflectionUiState())

    /** Call when the screen comes to the front: the day may have changed, and a failed read is retried. */
    fun refresh() = refreshes.update { it + 1 }

    fun tryExperiment() {
        val state = uiState.value
        val experiment = state.experiment ?: return
        if (state.isTrying) return
        saveFailed.value = false
        viewModelScope.launch {
            try {
                settings.setTriedExperiment(TriedExperiment(experiment.id, weeks.weekStart()))
            } catch (e: IOException) {
                saveFailed.value = true
            }
        }
    }

    private fun observe(current: Settings): Flow<ReflectionUiState> = flow {
        val today = clock.now().atZone(clock.zone).toLocalDate()
        // This week and the one before, without today: it is not over.
        val from = today.minusDays(2 * DAYS_PER_WEEK)
        val yesterday = today.minusDays(1)
        val start = from.atStartOfDay(clock.zone).toInstant()
        val end = today.atStartOfDay(clock.zone).toInstant()

        emitAll(
            combine(
                history.sessions(start, end),
                history.opens(start, end),
                history.dailySummaries(from, yesterday)
            ) { sessions, opens, summaries ->
                val days = recordedDays(from, yesterday, sessions, summaries, clock)
                val result = reflection.build(days, sessions, opens, current.targetPackages)
                // The one being tried stays for the week, even if the strongest insight changes.
                val tried = current.triedExperiment
                    ?.takeIf { it.weekStart == weeks.weekStart() }
                    ?.let { saved -> catalog.experiments.find { it.id == saved.id } }
                ReflectionUiState(
                    isLoading = false,
                    insights = result.insights,
                    experiment = tried ?: result.experiment,
                    isTrying = tried != null
                )
            }
        )
    }
        // Caught here, so that the next refresh reads again.
        .catch {
            onReadError(it)
            emit(ReflectionUiState(isLoading = false, loadFailed = true))
        }
        .flowOn(computeDispatcher)

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}

fun reflectionViewModelFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        ReflectionViewModel(
            history = LocalUsageHistory(container.localRepository),
            settings = container.settingsStore,
            clock = container.clock,
            // Matches assets/config/defaults.json until the loaded config is wired (#30).
            config = AppConfig(),
            catalog = container.insightCatalog,
            // The type only: a message could name apps.
            onReadError = { Log.w("ReflectionViewModel", "Could not read: ${it.javaClass.simpleName}") }
        )
    }
}
