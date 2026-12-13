package app.unscroll.ui.today

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.UnscrollApp
import app.unscroll.data.local.LocalUsageHistory
import app.unscroll.data.local.Settings
import app.unscroll.data.local.UsageHistory
import app.unscroll.data.local.recordedDays
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.mandarin.MandarinState
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.minutesIn
import app.unscroll.engine.plan.PlanSchedule
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.progress.TrendDirection
import app.unscroll.engine.time.Clock
import app.unscroll.mandarin.currentMandarin
import java.time.DayOfWeek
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How a day of this week's strip looks. */
enum class DayMark { GOOD, NOT_GOOD, NO_DATA, TODAY, LATER }

data class WeekDay(val date: LocalDate, val mark: DayMark)

/** Which greeting fits the time of day. */
enum class PartOfDay {
    MORNING,
    AFTERNOON,
    EVENING;

    companion object {
        private const val NOON = 12
        private const val SIX_PM = 18

        fun of(hour: Int): PartOfDay = when {
            hour < NOON -> MORNING
            hour < SIX_PM -> AFTERNOON
            else -> EVENING
        }
    }
}

data class TodayUiState(
    val isLoading: Boolean = true,
    val partOfDay: PartOfDay = PartOfDay.MORNING,
    val intentionalOpens: Int = 0,
    /** Opens of a target app where the person chose "I don't need this now". */
    val skippedOpens: Int = 0,
    val totalOpens: Int = 0,
    /** Monday to Sunday of the current week. */
    val week: List<WeekDay> = emptyList(),
    val targetMinutes: Int = 0,
    val planWeek: Int = 1,
    val planWeeks: Int = 1,
    /** The observation week, or nothing recorded yet. */
    val isLearning: Boolean = false,
    val goodDays: Int = 0,
    /** Null until both weeks have enough days. */
    val trend: TrendDirection? = null,
    /** Null until loaded. */
    val mandarin: MandarinState? = null,
    /** How many stages the mandarin has. */
    val mandarinStages: Int = 1,
    /** The mode [mandarin] was worked out in. */
    val demoMode: Boolean = false,
    val loadFailed: Boolean = false
) {
    val planDone: Boolean get() = planWeek > planWeeks
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val history: UsageHistory,
    settings: Flow<Settings>,
    private val clock: Clock,
    private val config: AppConfig,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val saveMandarinStage: suspend (stage: Int, demoMode: Boolean) -> Unit = { _, _ -> },
    private val onReadError: (Throwable) -> Unit = {},
    /** Called whenever a ripe mandarin is shown. It decides itself whether there is anything to send. */
    private val onRipe: () -> Unit = {}
) : ViewModel() {
    private val refreshes = MutableStateFlow(0)
    private val progress = ForgivingProgress(config.progress, clock)

    val uiState: StateFlow<TodayUiState> = combine(settings, refreshes) { current, _ -> current }
        .flatMapLatest(::observe)
        .stateIn(viewModelScope, SharingStarted.Lazily, TodayUiState())

    /** Call when the screen comes to the front: the day may have changed, and a failed read is retried. */
    fun refresh() = refreshes.update { it + 1 }

    /** Call once the grown mandarin has been seen, so that it never shrinks and doesn't grow twice. */
    fun onMandarinShown() {
        val state = uiState.value
        val mandarin = state.mandarin?.takeIf { it.grew } ?: return
        viewModelScope.launch { saveMandarinStage(mandarin.stage, state.demoMode) }
    }

    private fun observe(settings: Settings): Flow<TodayUiState> = flow {
        val today = clock.now().atZone(clock.zone).toLocalDate()
        // Good days need the week before the 1st, the weekly trend needs the last two weeks, and the mandarin needs
        // every day since install and the week before it.
        val from = minOf(
            today.withDayOfMonth(1).minusDays(DAYS_PER_WEEK),
            today.minusDays(2 * DAYS_PER_WEEK),
            (settings.installDate ?: today).minusDays(DAYS_PER_WEEK)
        )
        val start = from.atStartOfDay(clock.zone).toInstant()
        val todayStart = today.atStartOfDay(clock.zone).toInstant()
        val end = today.plusDays(1).atStartOfDay(clock.zone).toInstant()

        emitAll(
            combine(
                history.sessions(start, end),
                history.opens(todayStart, end),
                history.dailySummaries(from, today)
            ) { sessions, opens, summaries ->
                stateOf(settings, today, recordedDays(from, today, sessions, summaries, clock), opens)
            }.onEach { if (it.mandarin?.ripe == true) onRipe() }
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
        val installDate = settings.installDate ?: today
        val week = PlanSchedule.week(installDate, today)
        val observing = PlanSchedule.rampMultiplier(week, config.plan) == 0.0

        return TodayUiState(
            isLoading = false,
            partOfDay = PartOfDay.of(clock.now().atZone(clock.zone).hour),
            intentionalOpens = targetOpens.count { it.outcome == OpenOutcome.INTENTIONAL },
            skippedOpens = targetOpens.count { it.outcome == OpenOutcome.DISMISSED },
            week = weekOf(today, days, targets),
            totalOpens = targetOpens.size,
            targetMinutes = days.find { it.date == today }?.minutesIn(targets) ?: 0,
            planWeek = week,
            planWeeks = config.plan.weeks,
            isLearning = observing || (days.isEmpty() && targetOpens.isEmpty()),
            goodDays = progress.goodDaysThisMonth(days, targets),
            trend = progress.weeklyTrend(days, targets)?.direction,
            mandarin = currentMandarin(settings, today, days, config, progress),
            mandarinStages = config.mandarin.stageGoodDays.size,
            demoMode = settings.demoMode
        )
    }

    private fun weekOf(today: LocalDate, days: List<DayUsage>, targets: Set<String>): List<WeekDay> {
        val monday = today.with(DayOfWeek.MONDAY)
        val good = progress.goodDays(days, targets, monday, today)
        return (0 until DAYS_PER_WEEK).map { offset ->
            val date = monday.plusDays(offset)
            val mark = when {
                date == today -> DayMark.TODAY
                date > today -> DayMark.LATER
                else -> when (good[date]) {
                    true -> DayMark.GOOD
                    false -> DayMark.NOT_GOOD
                    null -> DayMark.NO_DATA
                }
            }
            WeekDay(date, mark)
        }
    }

    companion object {
        private const val DAYS_PER_WEEK = 7L

        val Factory = viewModelFactory {
            initializer {
                val container = (checkNotNull(this[APPLICATION_KEY]) as UnscrollApp).container
                TodayViewModel(
                    history = LocalUsageHistory(container.localRepository),
                    settings = container.settingsStore.settings,
                    clock = container.clock,
                    config = container.config,
                    saveMandarinStage = container.settingsStore::raiseMandarinMaxStage,
                    onRipe = container::reportReferral,
                    // The type only: a message could name apps.
                    onReadError = { Log.w("TodayViewModel", "Could not read: ${it.javaClass.simpleName}") }
                )
            }
        }
    }
}
