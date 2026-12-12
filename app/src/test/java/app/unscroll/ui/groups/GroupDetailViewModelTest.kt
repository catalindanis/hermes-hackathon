package app.unscroll.ui.groups

import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.data.remote.model.Member
import app.unscroll.engine.time.FakeClock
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
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GroupDetailViewModelTest {
    private val data = FakeGroupsData().apply {
        groups += group("g1")
        members += Member("me", "🦊 Ana", Instant.parse("2026-12-01T10:00:00Z"), isMe = true)
        members += Member("other", "🐼 Andrei", Instant.parse("2026-12-02T10:00:00Z"), isMe = false)
        templates += template()
    }

    private val clock = FakeClock(Instant.parse("2026-12-12T12:00:00Z"), ZoneId.of("Europe/Bucharest"))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(groupId: String = "g1") =
        GroupDetailViewModel(groupId, data, maxActiveGoals = 2, clock = clock).also { it.refresh() }

    @Test
    fun showsTheMembersAndTheGoalWithItsProgress() = runTest {
        data.goals += goal("a", "instagram_max_1h", LocalDate.of(2026, 12, 7))
        data.progress["a"] = 4

        val state = viewModel().uiState.value

        assertEquals("Night Owls", state.group?.name)
        assertEquals(listOf("🦊 Ana", "🐼 Andrei"), state.members.map { it.displayName })
        val item = state.goals.single()
        assertEquals("goal_title_instagram_max_1h", item.titleKey)
        assertEquals(4 to 5, item.daysDone to item.daysNeeded)
        assertEquals(6 to 7, item.dayNumber to item.durationDays)
        assertEquals(GoalThreshold.AppMinutes("com.instagram.android", 60), item.threshold)
        assertFalse(item.hasEnded)
    }

    @Test
    fun templatesShowDurationAndThreshold() = runTest {
        val item = viewModel().uiState.value.templates.single()

        assertEquals(7 to 5, item.durationDays to item.requiredDays)
        assertEquals(GoalThreshold.AppMinutes("com.instagram.android", 60), item.threshold)
    }

    @Test
    fun startingAGoalAddsItAndClosesThePicker() = runTest {
        val viewModel = viewModel()
        viewModel.openPicker()

        viewModel.startGoal("instagram_max_1h")

        assertEquals(listOf("startGoal:g1:instagram_max_1h"), data.calls)
        assertEquals(1, viewModel.uiState.value.goals.size)
        assertFalse(viewModel.uiState.value.picking)
        assertFalse(viewModel.uiState.value.starting)
    }

    @Test
    fun aGoalCanStartWithItsOwnDurationAndDays() = runTest {
        val viewModel = viewModel()

        viewModel.startGoal("instagram_max_1h", durationDays = 14, requiredDays = 10)

        assertEquals(listOf("startGoal:g1:instagram_max_1h:14:10"), data.calls)
    }

    @Test
    fun aDoubleTapStartsOneGoal() = runTest {
        data.writeGate = CompletableDeferred()
        val viewModel = viewModel()

        viewModel.startGoal("instagram_max_1h")
        viewModel.startGoal("instagram_max_1h")
        data.writeGate?.complete(Unit)

        assertEquals(1, data.calls.size)
    }

    @Test
    fun aFullGroupCannotStartMoreGoalsButEndedOnesDoNotCount() = runTest {
        data.templates += template("no_phone_after_11pm")
        data.templates += template("social_max_3h")
        data.goals += goal("a", "instagram_max_1h", LocalDate.of(2026, 12, 10))
        data.goals += goal("b", "no_phone_after_11pm", LocalDate.of(2026, 12, 11))
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.canStartGoal)

        data.goals[0] = goal("a", "instagram_max_1h", LocalDate.of(2026, 11, 1))
        viewModel.refresh()

        assertTrue(viewModel.uiState.value.goals[0].hasEnded)
        assertTrue(viewModel.uiState.value.canStartGoal)
    }

    @Test
    fun aReachedGoalStaysUntilItsWindowIsOverAndFreesItsPlace() = runTest {
        data.goals += goal("a", "instagram_max_1h", LocalDate.of(2026, 12, 7), GoalStatus.SUCCEEDED)
        data.goals += goal("old", "instagram_max_1h", LocalDate.of(2026, 11, 1), GoalStatus.SUCCEEDED)

        val state = viewModel().uiState.value

        val item = state.goals.single()
        assertEquals("a", item.id)
        assertTrue(item.reached)
        assertEquals(5 to 5, item.daysDone to item.daysNeeded)
        assertTrue(state.canStartGoal)
    }

    @Test
    fun aRunningGoalIsNotOfferedAgain() = runTest {
        data.templates += template("no_phone_after_11pm")
        data.goals += goal("a", "instagram_max_1h", LocalDate.of(2026, 12, 10))

        val state = viewModel().uiState.value

        assertEquals(listOf("no_phone_after_11pm"), state.openTemplates.map { it.id })
    }

    @Test
    fun aStartedGoalIsShownEvenIfReadingTheGroupThenFails() = runTest {
        data.afterStart = { data.failures["members"] = RemoteError.Kind.NETWORK }
        val viewModel = viewModel()

        viewModel.startGoal("instagram_max_1h")

        val state = viewModel.uiState.value
        assertEquals(listOf("goal_title_instagram_max_1h"), state.goals.map { it.titleKey })
        assertEquals(RemoteError.Kind.NETWORK, state.loadError?.kind)
        assertNull(state.startError)
        assertFalse(state.canStartGoal)
    }

    @Test
    fun goalDaysFollowTheServerDateNotTheLocalOne() = runTest {
        // Already the 14th in Bucharest, still the 13th for the server: the last day of this goal.
        clock.set(Instant.parse("2026-12-13T23:00:00Z"))
        data.goals += goal("a", "instagram_max_1h", LocalDate.of(2026, 12, 7))

        val item = viewModel().uiState.value.goals.single()

        assertFalse(item.hasEnded)
        assertEquals(7, item.dayNumber)
    }

    @Test
    fun aRefusedGoalKeepsItsErrorThroughTheReload() = runTest {
        data.failures["startGoal"] = RemoteError.Kind.TOO_MANY_GOALS
        val viewModel = viewModel()

        viewModel.startGoal("instagram_max_1h")

        assertEquals(RemoteError.Kind.TOO_MANY_GOALS, viewModel.uiState.value.startError?.kind)
        assertEquals("instagram_max_1h", viewModel.uiState.value.failedId)
        assertFalse(viewModel.uiState.value.starting)

        // The next read of the group clears the old failure.
        viewModel.refresh()
        assertNull(viewModel.uiState.value.startError)
    }

    @Test
    fun aFailedLoadCanBeRetried() = runTest {
        data.failures["goalProgress"] = RemoteError.Kind.NETWORK
        val viewModel = viewModel()
        assertEquals(RemoteError.Kind.NETWORK, viewModel.uiState.value.loadError?.kind)
        assertNull(viewModel.uiState.value.group)

        data.failures.clear()
        viewModel.refresh()

        assertNull(viewModel.uiState.value.loadError)
        assertEquals(2, viewModel.uiState.value.members.size)
    }

    @Test
    fun aGroupIAmNotInSaysSo() = runTest {
        val state = viewModel(groupId = "gone").uiState.value

        assertNull(state.group)
        assertEquals(RemoteError.Kind.NOT_MEMBER, state.loadError?.kind)
        assertFalse(state.canStartGoal)
    }
}
