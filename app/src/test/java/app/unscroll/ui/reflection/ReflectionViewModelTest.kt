package app.unscroll.ui.reflection

import app.unscroll.data.local.FakeUsageHistory
import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.insights.Experiment
import app.unscroll.engine.insights.ImprovementRule
import app.unscroll.engine.insights.InsightCatalog
import app.unscroll.engine.insights.InsightRuleRegistry
import app.unscroll.engine.insights.LongestScrollTimeRule
import app.unscroll.engine.insights.MostOpenedDayRule
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.FakeClock
import app.unscroll.ui.today.DayMark
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ReflectionViewModelTest {
    // A Wednesday, so the current week started on the 16th.
    private val today = LocalDate.of(2026, 3, 18)
    private val clock = FakeClock(at(today, hour = 20), ZoneOffset.UTC)
    private val history = FakeUsageHistory()
    private val dataStore = InMemoryDataStore()
    private val settings = SettingsStore(dataStore, defaultTargets = setOf(APP))
    private val catalog = InsightCatalog(
        listOf(
            Experiment("general", "experiment_water_first"),
            Experiment("for_day", "experiment_message_a_friend", MostOpenedDayRule.ID)
        )
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun at(date: LocalDate, hour: Int): Instant = date.atTime(hour, 0).toInstant(ZoneOffset.UTC)

    private fun session(daysAgo: Long, minutes: Long, hour: Int, pkg: String = APP): Session {
        val start = at(today.minusDays(daysAgo), hour)
        return Session(pkg, start, start + Duration.ofMinutes(minutes))
    }

    private fun opens(daysAgo: Long, count: Int, pkg: String = APP) =
        List(count) { OpenEvent(pkg, at(today.minusDays(daysAgo), hour = 9), OpenOutcome.INTENTIONAL) }

    /** A day of the week that stands out: six opens, one on each of two other days. */
    private fun busyDay(pkg: String = APP) = opens(1, 6, pkg) + opens(2, 1, pkg) + opens(3, 1, pkg)

    /** Data that gives all three rules something to say. */
    private fun fillThreeInsights() {
        history.opens.value = busyDay()
        history.sessions.value = (1L..3L).map { session(it, minutes = 40, hour = 21) } +
            (1L..3L).map { session(it, minutes = 5, hour = 8) } +
            (8L..10L).map { session(it, minutes = 120, hour = 12) }
    }

    /** Collects the state for the whole test, as the screen would. */
    private fun TestScope.viewModel(): ReflectionViewModel {
        val viewModel = ReflectionViewModel(
            history,
            settings,
            clock,
            AppConfig(),
            catalog,
            UnconfinedTestDispatcher()
        )
        backgroundScope.launch(UnconfinedTestDispatcher()) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun showsAtMostTwoInsightsAndOneExperiment() = runTest {
        fillThreeInsights()

        val state = viewModel().uiState.value

        assertEquals(2, state.insights.size)
        assertTrue(state.experiment in catalog.experiments)
        assertFalse(state.isTrying)
    }

    @Test
    fun hasAnExperimentButNoInsightWithoutData() = runTest {
        val state = viewModel().uiState.value

        assertEquals(emptyList(), state.insights)
        assertEquals("general", state.experiment?.id)
    }

    @Test
    fun marksEveryDayOfTheMonth() = runTest {
        // Three days of 60 minutes before 1 March, then a light 1st and a heavy 2nd.
        history.sessions.value = listOf(3L, 2L, 1L).map {
            val start = at(LocalDate.of(2026, 3, 1).minusDays(it), hour = 12)
            Session(APP, start, start + Duration.ofMinutes(60))
        } + listOf(1 to 10L, 2 to 90L).map { (day, minutes) ->
            val start = at(LocalDate.of(2026, 3, day), hour = 12)
            Session(APP, start, start + Duration.ofMinutes(minutes))
        }

        val state = viewModel().uiState.value

        assertEquals(31, state.month.size)
        assertEquals(DayMark.GOOD, state.month[0].mark)
        assertEquals(DayMark.NOT_GOOD, state.month[1].mark)
        assertEquals(DayMark.NO_DATA, state.month[2].mark)
        assertEquals(DayMark.TODAY, state.month[17].mark)
        assertEquals(DayMark.LATER, state.month[18].mark)
        assertEquals(1, state.goodDays)
    }

    @Test
    fun countsThePlanWeekFromTheInstallDate() = runTest {
        settings.ensureInstallDate(today.minusDays(15))

        val state = viewModel().uiState.value

        assertEquals(3, state.planWeek)
        assertEquals(AppConfig().plan.weeks, state.planWeeks)
    }

    @Test
    fun looksOnlyAtTheTargetApps() = runTest {
        history.opens.value = busyDay(OTHER_APP)

        assertEquals(emptyList(), viewModel().uiState.value.insights)
    }

    @Test
    fun tryItIsRememberedForTheWeek() = runTest {
        val viewModel = viewModel()

        viewModel.tryExperiment()

        assertTrue(viewModel.uiState.value.isTrying)
        assertTrue(viewModel().uiState.value.isTrying)
    }

    @Test
    fun theTriedExperimentStaysWhenTheInsightsChange() = runTest {
        val viewModel = viewModel()
        viewModel.tryExperiment()

        history.opens.value = busyDay()

        assertEquals(MostOpenedDayRule.ID, viewModel.uiState.value.insights.first().ruleId)
        assertEquals("general", viewModel.uiState.value.experiment?.id)
    }

    @Test
    fun aNewWeekOffersAnExperimentAgain() = runTest {
        val viewModel = viewModel()
        viewModel.tryExperiment()

        clock.advance(Duration.ofDays(5))
        viewModel.refresh()

        assertFalse(viewModel.uiState.value.isTrying)
    }

    @Test
    fun saysWhenTheChoiceWasNotSaved() = runTest {
        val viewModel = viewModel()
        dataStore.failWrites = true

        viewModel.tryExperiment()

        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.isTrying)
    }

    @Test
    fun aFailedReadShowsAMessageUntilTheNextRefresh() = runTest {
        history.failReads = true
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.loadFailed)

        history.failReads = false
        viewModel.refresh()

        assertFalse(viewModel.uiState.value.loadFailed)
    }

    @Test
    fun everyInsightRuleHasASentence() {
        val rules = InsightRuleRegistry.create(AppConfig().insights).map { it.id }.toSet()

        assertEquals(rules, InsightRenderers.byRuleId.keys)
        assertEquals(setOf(LongestScrollTimeRule.ID, MostOpenedDayRule.ID, ImprovementRule.ID), rules)
    }
}
