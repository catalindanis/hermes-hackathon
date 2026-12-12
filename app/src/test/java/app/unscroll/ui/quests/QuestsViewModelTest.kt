package app.unscroll.ui.quests

import app.unscroll.data.local.Settings
import app.unscroll.data.local.model.QuestProgress
import app.unscroll.engine.catalog.Quest
import app.unscroll.engine.catalog.Suggestion
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.SuggestionDone
import app.unscroll.engine.time.FakeClock
import app.unscroll.ui.onboarding.Hobby
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private class FakeQuestsData : QuestsData {
    val done = MutableStateFlow(emptyList<SuggestionDone>())
    val opens = MutableStateFlow(emptyList<OpenEvent>())
    val progress = MutableStateFlow(emptyMap<Pair<String, LocalDate>, Int>())
    var failWrites = false

    /** Holds back writes of done suggestions until completed, like a slow database. */
    var writeGate: CompletableDeferred<Unit>? = null

    override fun observeDone(from: Instant, to: Instant) = done.map { all ->
        all.filter { it.at >= from && it.at < to }
    }

    override fun observeOpens(from: Instant, to: Instant) =
        opens.map { all -> all.filter { it.at >= from && it.at < to } }

    override fun observeProgress(weekStart: LocalDate) = progress.map { all ->
        all.filterKeys { it.second == weekStart }.map { (key, count) -> QuestProgress(key.first, weekStart, count) }
    }

    override suspend fun saveProgress(progress: QuestProgress) {
        check(!failWrites) { "disk full" }
        this.progress.update { it + ((progress.questId to progress.weekStart) to progress.count) }
    }

    override suspend fun recordDone(done: SuggestionDone) {
        check(!failWrites) { "disk full" }
        writeGate?.await()
        this.done.update { it + done }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class QuestsViewModelTest {
    private val zone = ZoneId.of("Europe/Bucharest")

    // Thursday of the week that starts on Monday 2026-12-07.
    private val clock = FakeClock(at(10, 18), zone)
    private val monday = LocalDate.of(2026, 12, 7)
    private val data = FakeQuestsData()
    private val settings = MutableStateFlow(settings(hobby = null))

    private val quests = listOf(
        Quest("move", "quest_move", listOf("stretch", "walk"), weeklyTarget = 5),
        Quest("water", "quest_water", listOf("water"), weeklyTarget = 2),
        Quest("let_go", "quest_let_go", weeklyTarget = 3, openOutcome = OpenOutcome.DISMISSED)
    )
    private val suggestions = listOf(
        suggestion("stretch"),
        suggestion("water"),
        suggestion("walk", "walking"),
        suggestion("hobby_step", "drawing")
    )

    private fun at(day: Int, hour: Int): Instant = LocalDate.of(2026, 12, day).atTime(hour, 0).atZone(zone).toInstant()

    private fun suggestion(id: String, vararg hobbies: String) =
        Suggestion(id, "title_$id", "next_$id", hobbies.toList())

    private fun settings(hobby: String?) = Settings(null, emptySet(), hobby, false, emptyMap())

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** A ViewModel with a screen collecting its state. */
    private fun TestScope.viewModel(): QuestsViewModel {
        val viewModel = QuestsViewModel(quests, suggestions, data, settings, clock)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun QuestsViewModel.counts() = uiState.value.quests.associate { it.id to it.count }

    private fun QuestsViewModel.suggestion(id: String) = uiState.value.suggestions.single { it.id == id }

    @Test
    fun startsLoading() {
        val viewModel = QuestsViewModel(quests, suggestions, data, settings, clock)

        assertEquals(QuestsUiState(isLoading = true), viewModel.uiState.value)
    }

    @Test
    fun savesThisWeeksProgressAndShowsIt() = runTest {
        data.done.value = listOf(
            SuggestionDone("stretch", at(7, 9)),
            SuggestionDone("walk", at(9, 9)),
            SuggestionDone("water", at(6, 9)) // Sunday of the week before
        )
        data.opens.value = listOf(
            OpenEvent("a", at(8, 9), OpenOutcome.DISMISSED),
            OpenEvent("a", at(8, 10), OpenOutcome.INTENTIONAL)
        )

        val viewModel = viewModel()

        val expected = mapOf("move" to 2, "water" to 0, "let_go" to 1)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(expected, viewModel.counts())
        assertEquals(expected, data.progress.value.mapKeys { it.key.first })
        assertEquals(setOf(monday), data.progress.value.keys.map { it.second }.toSet())
    }

    @Test
    fun aQuestStopsAtItsTarget() = runTest {
        data.done.value = List(4) { SuggestionDone("water", at(8, 9 + it)) }

        val viewModel = viewModel()

        val water = viewModel.uiState.value.quests.single { it.id == "water" }
        assertEquals(2, water.count)
        assertTrue(water.completed)
    }

    @Test
    fun doneRecordsTheSuggestionOncePerDay() = runTest {
        val viewModel = viewModel()

        viewModel.markDone("water")
        viewModel.markDone("water")

        assertEquals(listOf(SuggestionDone("water", clock.now())), data.done.value)
        assertTrue(viewModel.suggestion("water").doneToday)
        assertFalse(viewModel.suggestion("walk").doneToday)
        assertEquals(1, viewModel.counts()["water"])
    }

    @Test
    fun doneShowsTheQuestItCountedTowardUntilDismissed() = runTest {
        val viewModel = viewModel()
        assertNull(viewModel.uiState.value.celebration)

        viewModel.markDone("walk")

        val celebration = viewModel.uiState.value.celebration
        assertEquals(LocalDate.of(2026, 12, 10), celebration?.date)
        assertEquals("walk", celebration?.suggestionId)
        assertEquals(QuestItem("move", "quest_move", count = 1, target = 5), celebration?.quest)

        viewModel.dismissCelebration()
        assertNull(viewModel.uiState.value.celebration)
    }

    @Test
    fun aSuggestionOfNoQuestCelebratesWithoutOne() = runTest {
        val viewModel = viewModel()

        viewModel.markDone("hobby_step")

        assertNull(viewModel.uiState.value.celebration?.quest)
        assertEquals("hobby_step", viewModel.uiState.value.celebration?.suggestionId)
    }

    @Test
    fun aSecondDoneTheSameDayDoesNotCelebrateAgain() = runTest {
        val viewModel = viewModel()
        viewModel.markDone("water")
        viewModel.dismissCelebration()

        viewModel.markDone("water")

        assertNull(viewModel.uiState.value.celebration)
    }

    @Test
    fun aSecondTapWhileTheFirstIsSavingRecordsNothing() = runTest {
        val viewModel = viewModel()
        val gate = CompletableDeferred<Unit>()
        data.writeGate = gate

        viewModel.markDone("water")
        viewModel.markDone("water")
        gate.complete(Unit)

        assertEquals(1, data.done.value.size)
    }

    @Test
    fun theNextDayItCanBeDoneAgain() = runTest {
        val viewModel = viewModel()
        viewModel.markDone("water")

        clock.advance(Duration.ofDays(1))
        viewModel.refresh()
        assertFalse(viewModel.suggestion("water").doneToday)
        assertEquals(1, viewModel.counts()["water"])

        viewModel.markDone("water")
        assertEquals(2, data.done.value.size)
        assertEquals(2, viewModel.counts()["water"])
    }

    @Test
    fun aNewWeekStartsAtZero() = runTest {
        val viewModel = viewModel()
        viewModel.markDone("water")

        clock.set(at(14, 8))
        viewModel.refresh()

        assertEquals(0, viewModel.counts()["water"])
        assertEquals(1, data.progress.value["water" to monday])
    }

    @Test
    fun theHobbySuggestionComesFirst() = runTest {
        val viewModel = viewModel()
        assertEquals(
            listOf("stretch", "water", "walk", "hobby_step"),
            viewModel.uiState.value.suggestions.map {
                it.id
            }
        )

        settings.value = settings(hobby = "walking")

        assertEquals(
            listOf("walk", "stretch", "water", "hobby_step"),
            viewModel.uiState.value.suggestions.map {
                it.id
            }
        )
    }

    @Test
    fun theHobbyStepNamesTheHobby() = runTest {
        settings.value = settings(hobby = "drawing")

        val viewModel = viewModel()

        assertEquals(Hobby.DRAWING, viewModel.uiState.value.suggestions.first().hobby)
        assertEquals("hobby_step", viewModel.uiState.value.suggestions.first().id)
        assertNull(viewModel.suggestion("walk").hobby)
    }

    @Test
    fun aFailedSaveShowsAMessageAndCanBeTriedAgain() = runTest {
        val viewModel = viewModel()
        data.failWrites = true
        viewModel.markDone("water")
        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.suggestion("water").doneToday)

        data.failWrites = false
        viewModel.markDone("water")

        assertFalse(viewModel.uiState.value.saveFailed)
        assertTrue(viewModel.suggestion("water").doneToday)
    }
}
