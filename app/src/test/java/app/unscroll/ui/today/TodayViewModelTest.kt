package app.unscroll.ui.today

import app.unscroll.data.local.FakeUsageHistory
import app.unscroll.data.local.Settings
import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.progress.TrendDirection
import app.unscroll.engine.time.FakeClock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val APP = "com.instagram.android"
private const val OTHER_APP = "com.example.notes"

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    // A Wednesday.
    private val today = LocalDate.of(2026, 3, 18)
    private val clock = FakeClock(at(today, hour = 20), ZoneOffset.UTC)
    private val repository = FakeUsageHistory()
    private val settings = MutableStateFlow(
        Settings(
            installDate = today.minusDays(16),
            targetPackages = setOf(APP),
            hobby = null,
            demoMode = false,
            configOverrides = emptyMap()
        )
    )

    private val savedStages = mutableListOf<Int>()

    private val readErrors = mutableListOf<Throwable>()

    private var ripeCalls = 0

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun at(date: LocalDate, hour: Int): Instant = date.atTime(hour, 0).toInstant(ZoneOffset.UTC)

    private fun session(date: LocalDate, minutes: Long, hour: Int = 10, pkg: String = APP): Session {
        val start = at(date, hour)
        return Session(pkg, start, start + Duration.ofMinutes(minutes))
    }

    private fun summary(date: LocalDate, minutes: Int) =
        DailySummary(date, appMinutes = mapOf(APP to minutes), intentionalOpens = 0, totalOpens = 0)

    private fun open(outcome: OpenOutcome, date: LocalDate = today, pkg: String = APP) =
        OpenEvent(pkg, at(date, hour = 9), outcome)

    /** Collects the state for the whole test, as the screen would. */
    private fun TestScope.viewModel(): TodayViewModel {
        val viewModel = TodayViewModel(
            repository,
            settings,
            clock,
            AppConfig(),
            UnconfinedTestDispatcher(),
            saveMandarinStage = { stage, demoMode ->
                savedStages += stage
                if (demoMode == settings.value.demoMode) {
                    settings.value = settings.value.copy(mandarinMaxStage = stage)
                }
            },
            onReadError = { readErrors += it },
            onRipe = { ripeCalls++ }
        )
        backgroundScope.launch(UnconfinedTestDispatcher()) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun tellsAboutARipeMandarinOnly() = runTest {
        viewModel()
        assertEquals(0, ripeCalls)

        settings.value = settings.value.copy(mandarinMaxStage = AppConfig().mandarin.stageGoodDays.lastIndex)

        assertEquals(1, ripeCalls)
    }

    @Test
    fun countsTodaysIntentionalOpensOfTheTargetApps() = runTest {
        repository.opens.value = listOf(
            open(OpenOutcome.INTENTIONAL),
            open(OpenOutcome.INTENTIONAL),
            open(OpenOutcome.DISMISSED),
            open(OpenOutcome.INTENTIONAL, pkg = OTHER_APP),
            open(OpenOutcome.INTENTIONAL, date = today.minusDays(1))
        )

        val state = viewModel().uiState.value

        assertEquals(2, state.intentionalOpens)
        assertEquals(3, state.totalOpens)
    }

    @Test
    fun countsTodaysSkippedOpens() = runTest {
        repository.opens.value = listOf(
            open(OpenOutcome.DISMISSED),
            open(OpenOutcome.DISMISSED, pkg = OTHER_APP),
            open(OpenOutcome.IGNORED)
        )

        assertEquals(1, viewModel().uiState.value.skippedOpens)
    }

    @Test
    fun marksEachDayOfThisWeek() = runTest {
        // Monday 16 March is lighter than the three days before it; Tuesday is heavier; today is Wednesday.
        repository.sessions.value = (4 downTo 2).map { session(LocalDate.of(2026, 3, 16).minusDays(it.toLong()), 60) } +
            session(LocalDate.of(2026, 3, 16), minutes = 30) +
            session(LocalDate.of(2026, 3, 17), minutes = 90)

        val marks = viewModel().uiState.value.week.map { it.mark }

        assertEquals(
            listOf(DayMark.GOOD, DayMark.NOT_GOOD, DayMark.TODAY) + List(4) { DayMark.LATER },
            marks
        )
        assertEquals(LocalDate.of(2026, 3, 16), viewModel().uiState.value.week.first().date)
    }

    @Test
    fun greetsByTheTimeOfDay() = runTest {
        assertEquals(PartOfDay.EVENING, viewModel().uiState.value.partOfDay)
        assertEquals(PartOfDay.MORNING, PartOfDay.of(6))
        assertEquals(PartOfDay.AFTERNOON, PartOfDay.of(12))
        assertEquals(PartOfDay.EVENING, PartOfDay.of(18))
    }

    @Test
    fun aPastDayWithoutDataHasNoMark() = runTest {
        assertEquals(DayMark.NO_DATA, viewModel().uiState.value.week.first().mark)
    }

    @Test
    fun addsUpTodaysTimeInTheTargetApps() = runTest {
        repository.sessions.value = listOf(
            session(today, minutes = 20),
            session(today, minutes = 50, hour = 14),
            session(today, minutes = 60, hour = 16, pkg = OTHER_APP),
            session(today.minusDays(1), minutes = 90)
        )

        assertEquals(70, viewModel().uiState.value.targetMinutes)
    }

    @Test
    fun countsThePlanWeekFromTheInstallDate() = runTest {
        val state = viewModel().uiState.value

        assertEquals(3, state.planWeek)
        assertEquals(8, state.planWeeks)
        assertFalse(state.planDone)
    }

    @Test
    fun thePlanIsDoneAfterItsLastWeek() = runTest {
        settings.value = settings.value.copy(installDate = today.minusDays(56))

        assertTrue(viewModel().uiState.value.planDone)
    }

    @Test
    fun isLearningInTheObservationWeek() = runTest {
        settings.value = settings.value.copy(installDate = today.minusDays(2))
        repository.sessions.value = listOf(session(today, minutes = 5))

        assertTrue(viewModel().uiState.value.isLearning)
    }

    @Test
    fun isLearningUntilSomethingIsRecorded() = runTest {
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLearning)

        repository.opens.value = listOf(open(OpenOutcome.DISMISSED))

        assertFalse(viewModel.uiState.value.isLearning)
    }

    @Test
    fun daysWithoutDataAreNotGoodDays() = runTest {
        val viewModel = viewModel()
        assertEquals(0, viewModel.uiState.value.goodDays)

        // Three days to compare with, then a lighter one.
        repository.sessions.value = (8 downTo 6).map { session(today.minusDays(it.toLong()), minutes = 60) } +
            session(today.minusDays(5), minutes = 30)

        assertEquals(1, viewModel.uiState.value.goodDays)
    }

    @Test
    fun aSavedSummaryMakesADayWithoutSessionsCount() = runTest {
        repository.summaries.value = listOf(2L, 3L).map {
            DailySummary(today.minusDays(it), appMinutes = emptyMap(), intentionalOpens = 0, totalOpens = 0)
        }

        assertEquals(2, viewModel().uiState.value.goodDays)
    }

    @Test
    fun usesTheMinutesOfSavedSummaries() = runTest {
        repository.summaries.value = (1L..3L).map { summary(today.minusDays(it), minutes = 30) } +
            (8L..10L).map { summary(today.minusDays(it), minutes = 60) }

        assertEquals(TrendDirection.LESS, viewModel().uiState.value.trend)
    }

    @Test
    fun aRunningSessionCountsUpToNow() = runTest {
        repository.sessions.value = listOf(Session(APP, at(today, hour = 19), end = null))
        val viewModel = viewModel()
        assertEquals(60, viewModel.uiState.value.targetMinutes)

        clock.advance(Duration.ofMinutes(30))
        viewModel.refresh()

        assertEquals(90, viewModel.uiState.value.targetMinutes)
    }

    @Test
    fun readsTheWeekBeforeTheFirstOfTheMonth() = runTest {
        // 30 March: the good day is the 2nd, compared with three days in February.
        clock.advance(Duration.ofDays(12))
        repository.sessions.value = (26..28).map { session(LocalDate.of(2026, 2, it), minutes = 60) } +
            session(LocalDate.of(2026, 3, 2), minutes = 30)

        assertEquals(1, viewModel().uiState.value.goodDays)
    }

    @Test
    fun readsTwoWeeksBackEarlyInTheMonth() = runTest {
        // 2 April: last week is 19 to 25 March, before the week that ends on the 1st.
        clock.advance(Duration.ofDays(15))
        val now = LocalDate.of(2026, 4, 2)
        repository.sessions.value = (1L..3L).map { session(now.minusDays(it), minutes = 30) } +
            (12L..14L).map { session(now.minusDays(it), minutes = 60) }

        assertEquals(TrendDirection.LESS, viewModel().uiState.value.trend)
    }

    @Test
    fun comparesThisWeekWithLastWeek() = runTest {
        repository.sessions.value = (1L..3L).map { session(today.minusDays(it), minutes = 30) } +
            (8L..10L).map { session(today.minusDays(it), minutes = 60) }

        assertEquals(TrendDirection.LESS, viewModel().uiState.value.trend)
    }

    @Test
    fun hasNoTrendWithoutEnoughDays() = runTest {
        repository.sessions.value = (1L..3L).map { session(today.minusDays(it), minutes = 30) } +
            (8L..9L).map { session(today.minusDays(it), minutes = 60) }

        assertNull(viewModel().uiState.value.trend)
    }

    @Test
    fun refreshMovesToTheNewDay() = runTest {
        repository.opens.value = listOf(open(OpenOutcome.INTENTIONAL))
        val viewModel = viewModel()
        assertEquals(1, viewModel.uiState.value.totalOpens)

        clock.advance(Duration.ofDays(1))
        viewModel.refresh()

        assertEquals(0, viewModel.uiState.value.totalOpens)
    }

    @Test
    fun aFailedReadShowsAMessageUntilTheNextRefresh() = runTest {
        repository.failReads = true
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.loadFailed)
        assertEquals(1, readErrors.size)

        repository.failReads = false
        viewModel.refresh()

        assertFalse(viewModel.uiState.value.loadFailed)
    }

    /** Installed in [week], with three heavy days before that and then [good] lighter days. */
    private fun mandarinHistory(week: Int, good: Int, installDaysAgo: Long = 7L * (week - 1)) {
        val installDate = today.minusDays(installDaysAgo)
        settings.value = settings.value.copy(installDate = installDate)
        repository.sessions.value = (1L..3L).map { session(installDate.minusDays(it), minutes = 120) } +
            (0 until good).map { session(installDate.plusDays(it.toLong()), minutes = 60L - it) }
    }

    @Test
    fun countsGoodDaysSinceInstallBeyondThisMonth() = runTest {
        // Installed in January: the good days are older than this month and the last two weeks.
        mandarinHistory(week = 9, good = 12)

        val mandarin = viewModel().uiState.value.mandarin!!

        assertEquals(12, mandarin.goodDays)
        assertEquals(2, mandarin.stage)
        assertEquals(1, mandarin.goodDaysToNext)
        assertNull(mandarin.nextStageWeek)
    }

    @Test
    fun saysWhenOnlyThePlanWeekHoldsTheMandarinBack() = runTest {
        // The last day of week 2 already has the 13 good days that stage 3 asks for.
        mandarinHistory(week = 2, good = 13, installDaysAgo = 13)

        val mandarin = viewModel().uiState.value.mandarin!!

        assertEquals(2, mandarin.stage)
        assertNull(mandarin.goodDaysToNext)
        assertEquals(3, mandarin.nextStageWeek)
    }

    @Test
    fun aBadStretchNeverShrinksTheMandarin() = runTest {
        mandarinHistory(week = 5, good = 2)
        settings.value = settings.value.copy(mandarinMaxStage = 3)

        val mandarin = viewModel().uiState.value.mandarin!!

        assertEquals(3, mandarin.stage)
        assertFalse(mandarin.grew)
        assertEquals(18, mandarin.goodDaysToNext)
    }

    @Test
    fun savesAGrownStageOnceItWasShown() = runTest {
        mandarinHistory(week = 5, good = 12)
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.mandarin!!.grew)

        viewModel.onMandarinShown()
        viewModel.onMandarinShown()

        assertEquals(listOf(2), savedStages)
        assertFalse(viewModel.uiState.value.mandarin!!.grew)
    }
}
