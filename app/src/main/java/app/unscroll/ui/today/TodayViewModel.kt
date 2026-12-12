package app.unscroll.ui.today

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.UnscrollApp
import app.unscroll.data.local.Settings
import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.DayUsages
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.model.minutesIn
import app.unscroll.engine.plan.PlanSchedule
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.progress.TrendDirection
import app.unscroll.engine.time.Clock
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

data class TodayUiState(
    val isLoading: Boolean = true,
    val intentionalOpens: Int = 0,
    val totalOpens: Int = 0,
    val targetMinutes: Int = 0,
    val planWeek: Int = 1,
    val planWeeks: Int = 1,
    /** The observation week, or nothing recorded yet. */
    val isLearning: Boolean = false,
    val goodDays: Int = 0,
    /** Null until both weeks have enough days. */
    val trend: TrendDirection? = null,
    val loadFailed: Boolean = false
) {
    val planDone: Boolean get() = planWeek > planWeeks
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val repository: TodayRepository,
    settings: Flow<Settings>,
    private val clock: Clock,
    private val config: AppConfig,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val onReadError: (Throwable) -> Unit = {}
) : ViewModel() {
    private val refreshes = MutableStateFlow(0)
    private val progress = ForgivingProgress(config.progress, clock)

    val uiState: StateFlow<TodayUiState> = combine(settings, refreshes) { current, _ -> current }
        .flatMapLatest(::observe)
        .stateIn(viewModelScope, SharingStarted.Lazily, TodayUiState())

    /** Call when the screen comes to the front: the day may have changed, and a failed read is retried. */
    fun refresh() = refreshes.update { it + 1 }

    private fun observe(settings: Settings): Flow<TodayUiState> = flow {
        val today = clock.now().atZone(clock.zone).toLocalDate()
        // Good days need the week before the 1st, and the weekly trend needs the last two weeks.
        val from = minOf(today.withDayOfMonth(1).minusDays(DAYS_PER_WEEK), today.minusDays(2 * DAYS_PER_WEEK))
        val start = from.atStartOfDay(clock.zone).toInstant()
        val todayStart = today.atStartOfDay(clock.zone).toInstant()
        val end = today.plusDays(1).atStartOfDay(clock.zone).toInstant()

        emitAll(
            combine(
                repository.sessions(start, end),
                repository.opens(todayStart, end),
                repository.dailySummaries(from, today)
            ) { sessions, opens, summaries ->
                stateOf(settings, today, recordedDays(from, today, sessions, summaries), opens)
            }
        )
    }
        // Caught here, so that the next refresh reads again.
        .catch {
            onReadError(it)
            emit(TodayUiState(isLoading = false, loadFailed = true))
        }
        .flowOn(computeDispatcher)

    private fun stateOf(
        settings: Settings,
        today: LocalDate,
        days: List<DayUsage>,
        opens: List<OpenEvent>
    ): TodayUiState {
        val targets = settings.targetPackages
        val targetOpens = opens.filter { it.pkg in targets }
        val week = PlanSchedule.week(settings.installDate ?: today, today)
        val observing = PlanSchedule.rampMultiplier(week, config.plan) == 0.0

        return TodayUiState(
            isLoading = false,
            intentionalOpens = targetOpens.count { it.outcome == OpenOutcome.INTENTIONAL },
            totalOpens = targetOpens.size,
            targetMinutes = days.find { it.date == today }?.minutesIn(targets) ?: 0,
            planWeek = week,
            planWeeks = config.plan.weeks,
            isLearning = observing || (days.isEmpty() && targetOpens.isEmpty()),
            goodDays = progress.goodDaysThisMonth(days, targets),
            trend = progress.weeklyTrend(days, targets)?.direction
        )
    }

    /**
     * Only days with sessions or a saved summary. A day without data would otherwise look like a day with no
     * time in the apps, which counts as a good day.
     */
    private fun recordedDays(
        from: LocalDate,
        today: LocalDate,
        sessions: List<Session>,
        summaries: List<DailySummary>
    ): List<DayUsage> {
        val summaryByDate = summaries.associateBy { it.date }
        val now = clock.now()
        return generateSequence(from) { it.plusDays(1) }
            .takeWhile { it <= today }
            .mapNotNull { date ->
                DayUsages.forDate(date, sessions, clock.zone, now).takeIf { it.activeIntervals.isNotEmpty() }
                    ?: summaryByDate[date]?.let { DayUsage(date, it.appMinutes, emptyList()) }
            }
            .toList()
    }

    companion object {
        private const val DAYS_PER_WEEK = 7L

        val Factory = viewModelFactory {
            initializer {
                val container = (checkNotNull(this[APPLICATION_KEY]) as UnscrollApp).container
                TodayViewModel(
                    repository = LocalTodayRepository(container.localRepository),
                    settings = container.settingsStore.settings,
                    clock = container.clock,
                    // Matches assets/config/defaults.json until the loaded config is wired (#30).
                    config = AppConfig(),
                    // The type only: a message could name apps.
                    onReadError = { Log.w("TodayViewModel", "Could not read: ${it.javaClass.simpleName}") }
                )
            }
        }
    }
}
