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
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.plan.PlanSchedule
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.quests.QuestRules
import app.unscroll.engine.time.Clock
import app.unscroll.ui.today.DayMark
import app.unscroll.ui.today.WeekDay
import java.io.IOException
import java.time.LocalDate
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
    val saveFailed: Boolean = false,
    val planWeek: Int = 1,
    val planWeeks: Int = 1,
    /** Every day of this month, from the 1st. */
    val month: List<WeekDay> = emptyList()
) {
    val goodDays: Int get() = month.count { it.mark == DayMark.GOOD }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReflectionViewModel(
    private val history: UsageHistory,
    private val settings: SettingsStore,
    private val clock: Clock,
    private val config: AppConfig,
    private val catalog: InsightCatalog,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val onReadError: (Throwable) -> Unit = {}
) : ViewModel() {
    private val reflection = WeeklyReflection(config, clock, catalog)
    private val progress = ForgivingProgress(config.progress, clock)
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
        // The month's good days also need the week before the 1st.
        val monthStart = today.withDayOfMonth(1)
        val readFrom = minOf(from, monthStart.minusDays(DAYS_PER_WEEK))

        emitAll(
            combine(
                history.sessions(readFrom.atStartOfDay(clock.zone).toInstant(), end),
                history.opens(start, end),
                history.dailySummaries(readFrom, yesterday)
            ) { allSessions, opens, summaries ->
                val allDays = recordedDays(readFrom, yesterday, allSessions, summaries, clock)
                // The insights look at the last two weeks only, as before.
                val days = allDays.filter { it.date >= from }
                val sessions = allSessions.filter { (it.end ?: end) > start }
                val result = reflection.build(days, sessions, opens, current.targetPackages)
                // The one being tried stays for the week, even if the strongest insight changes.
                val tried = current.triedExperiment
                    ?.takeIf { it.weekStart == weeks.weekStart() }
                    ?.let { saved -> catalog.experiments.find { it.id == saved.id } }
                ReflectionUiState(
                    isLoading = false,
                    insights = result.insights,
                    experiment = tried ?: result.experiment,
                    isTrying = tried != null,
                    planWeek = PlanSchedule.week(current.installDate ?: today, today),
                    planWeeks = config.plan.weeks,
                    month = monthOf(today, allDays, current.targetPackages)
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

    private fun monthOf(today: LocalDate, days: List<DayUsage>, targets: Set<String>): List<WeekDay> {
        val first = today.withDayOfMonth(1)
        val good = progress.goodDays(days, targets, first, today)
        return (0 until today.lengthOfMonth()).map { offset ->
            val date = first.plusDays(offset.toLong())
            val mark = when {
                date == today -> DayMark.TODAY
                date > today -> DayMark.LATER
                good[date] == true -> DayMark.GOOD
                good[date] == false -> DayMark.NOT_GOOD
                else -> DayMark.NO_DATA
            }
            WeekDay(date, mark)
        }
    }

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
            config = container.config,
            catalog = container.insightCatalog,
            // The type only: a message could name apps.
            onReadError = { Log.w("ReflectionViewModel", "Could not read: ${it.javaClass.simpleName}") }
        )
    }
}
