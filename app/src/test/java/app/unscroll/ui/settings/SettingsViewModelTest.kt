package app.unscroll.ui.settings

import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Group
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.config.ConfigOverrides
import app.unscroll.sync.SyncReport
import app.unscroll.ui.groups.group
import app.unscroll.ui.onboarding.TargetChoice
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val INSTAGRAM = "com.instagram.android"
private const val TIKTOK = "com.zhiliaoapp.musically"

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dataStore = InMemoryDataStore()
    private val settings = SettingsStore(dataStore, defaultTargets = setOf(INSTAGRAM, TIKTOK))
    private var enables = 0
    private var disables = 0
    private var enable: suspend () -> Unit = { enables++ }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private var report = SyncReport()
    private var evaluations = 0
    private val jumps = mutableListOf<Int>()
    private var demoGroup: Result<Group> = Result.success(group("g1"))

    private fun viewModel() = SettingsViewModel(
        settings,
        AppConfig(),
        { enable() },
        { disables++ },
        { jumps += it },
        {
            evaluations++
            report
        },
        { demoGroup }
    )

    private fun SettingsViewModel.value(timing: Timing) = uiState.value.timings.first { it.timing == timing }

    private suspend fun savedConfig() = ConfigOverrides.merge(AppConfig(), settings.settings.first().configOverrides)

    @Test
    fun showsTheTargetAppsAndTheDefaultTimings() = runTest {
        val state = viewModel().uiState.value

        assertEquals(listOf(TargetChoice(INSTAGRAM, true), TargetChoice(TIKTOK, true)), state.targets)
        assertEquals(listOf(15, 30, 25, 10), state.timings.map { it.minutes })
    }

    @Test
    fun savesTheTargetApps() = runTest {
        settings.setTargetPackages(setOf(INSTAGRAM, TIKTOK, "com.example.feed"))
        val viewModel = viewModel()

        viewModel.setTargetSelected(TIKTOK, false)

        assertEquals(setOf(INSTAGRAM, "com.example.feed"), settings.settings.first().targetPackages)
        assertEquals(TargetChoice(TIKTOK, false), viewModel.uiState.value.targets[1])
    }

    @Test
    fun savesTimingsAsConfigOverrides() = runTest {
        val viewModel = viewModel()

        viewModel.changeTiming(Timing.STOPPING_POINT, up = true)
        viewModel.changeTiming(Timing.HAPTIC_INTERVAL, up = false)

        assertEquals(30, savedConfig().stoppingPoint.minutes)
        assertEquals(5, savedConfig().haptic.intervalMinutes)
        assertEquals(30, viewModel.value(Timing.STOPPING_POINT).minutes)
    }

    @Test
    fun keepsTheOtherOverrides() = runTest {
        settings.setConfigOverrides(mapOf("demo.timeScale" to JsonPrimitive(30)))

        viewModel().changeTiming(Timing.FADE_START, up = true)

        assertEquals(30, savedConfig().demo.timeScale)
        assertEquals(20, savedConfig().fade.startMinutes)
    }

    @Test
    fun theFadeStartsBeforeItIsComplete() = runTest {
        val viewModel = viewModel()

        repeat(5) { viewModel.changeTiming(Timing.FADE_START, up = true) }

        assertEquals(25, viewModel.value(Timing.FADE_START).minutes)
        assertFalse(viewModel.value(Timing.FADE_START).canIncrease)
        assertFalse(viewModel.value(Timing.FADE_END).canDecrease)
        assertTrue(viewModel.value(Timing.FADE_END).canIncrease)
    }

    @Test
    fun stopsAtTheLimits() = runTest {
        val viewModel = viewModel()

        repeat(10) { viewModel.changeTiming(Timing.HAPTIC_INTERVAL, up = false) }

        assertEquals(5, viewModel.value(Timing.HAPTIC_INTERVAL).minutes)
        assertFalse(viewModel.value(Timing.HAPTIC_INTERVAL).canDecrease)
    }

    @Test
    fun aValueOutsideTheLimitsStepsBackIntoThem() = runTest {
        settings.setConfigOverrides(mapOf("stoppingPoint.minutes" to JsonPrimitive(120)))
        val viewModel = viewModel()
        assertFalse(viewModel.value(Timing.STOPPING_POINT).canIncrease)

        viewModel.changeTiming(Timing.STOPPING_POINT, up = false)

        assertEquals(90, savedConfig().stoppingPoint.minutes)
    }

    @Test
    fun saysWhenAChangeWasNotSaved() = runTest {
        val viewModel = viewModel()
        dataStore.failWrites = true

        viewModel.changeTiming(Timing.STOPPING_POINT, up = true)

        assertTrue(viewModel.uiState.value.saveFailed)
        assertNull(settings.settings.first().configOverrides["stoppingPoint.minutes"])
    }

    @Test
    fun theDemoSectionAppearsAfterFiveTaps() = runTest {
        val viewModel = viewModel()

        repeat(4) { viewModel.onVersionTap() }
        assertFalse(viewModel.uiState.value.showDemo)

        viewModel.onVersionTap()
        assertTrue(viewModel.uiState.value.showDemo)
    }

    @Test
    fun theDemoSectionStaysWhileDemoModeIsOn() = runTest {
        val viewModel = viewModel()

        settings.startDemo(Instant.EPOCH, LocalDate.of(2026, 3, 18))

        assertTrue(viewModel.uiState.value.showDemo)
        assertTrue(viewModel.uiState.value.demoMode)
    }

    @Test
    fun enablesAndDisablesDemoMode() = runTest {
        val viewModel = viewModel()

        viewModel.onEnableDemo()
        viewModel.onDisableDemo()

        assertEquals(1, enables)
        assertEquals(1, disables)
    }

    @Test
    fun ignoresTapsWhileWorking() = runTest {
        val gate = CompletableDeferred<Unit>()
        enable = {
            enables++
            gate.await()
        }
        val viewModel = viewModel()

        viewModel.onEnableDemo()
        viewModel.onEnableDemo()
        viewModel.onDisableDemo()
        assertTrue(viewModel.uiState.value.busy)
        gate.complete(Unit)

        assertEquals(1, enables)
        assertEquals(0, disables)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun showsAMessageWhenSomethingFails() = runTest {
        enable = { throw IOException("disk full") }
        val viewModel = viewModel()

        viewModel.onEnableDemo()

        assertTrue(viewModel.uiState.value.failed)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun evaluatingTodayShowsHowManyResultsWereSent() = runTest {
        report = SyncReport(resultsSent = 2)
        val viewModel = viewModel()
        assertNull(viewModel.uiState.value.evaluation)

        viewModel.onEvaluateToday()

        assertEquals(1, evaluations)
        assertEquals(Evaluation.Sent(2), viewModel.uiState.value.evaluation)
        assertFalse(viewModel.uiState.value.busy)
        assertFalse(viewModel.uiState.value.failed)
    }

    @Test
    fun evaluatingTodayWithNothingToSendSaysSo() = runTest {
        val viewModel = viewModel()

        viewModel.onEvaluateToday()

        assertEquals(Evaluation.NothingToSend, viewModel.uiState.value.evaluation)
    }

    @Test
    fun evaluatingTodayShowsTheFriendlyErrorAndClearsTheOldResult() = runTest {
        val viewModel = viewModel()
        report = SyncReport(resultsSent = 1)
        viewModel.onEvaluateToday()

        report = SyncReport(error = RemoteError(RemoteError.Kind.NETWORK))
        viewModel.onEvaluateToday()

        assertEquals(Evaluation.Failed(RemoteError.Kind.NETWORK.messageRes), viewModel.uiState.value.evaluation)
    }

    @Test
    fun jumpingToAWeekReloadsTheDemoWithIt() = runTest {
        val viewModel = viewModel()

        viewModel.onJumpToWeek(4)
        viewModel.onJumpToWeek(8)

        assertEquals(listOf(4, 8), jumps)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun evaluatingTodayIgnoresTapsWhileWorking() = runTest {
        val gate = CompletableDeferred<Unit>()
        val viewModel = SettingsViewModel(settings, AppConfig(), {}, {}, {}, {
            evaluations++
            gate.await()
            SyncReport(resultsSent = 1)
        }, { demoGroup })

        viewModel.onEvaluateToday()
        viewModel.onEvaluateToday()
        assertTrue(viewModel.uiState.value.busy)
        gate.complete(Unit)

        assertEquals(1, evaluations)
        assertEquals(Evaluation.Sent(1), viewModel.uiState.value.evaluation)
    }

    @Test
    fun evaluatingTodayShowsAMessageWhenItBreaks() = runTest {
        val viewModel =
            SettingsViewModel(settings, AppConfig(), {}, {}, {}, { throw IOException("disk full") }, { demoGroup })

        viewModel.onEvaluateToday()

        assertTrue(viewModel.uiState.value.failed)
        assertNull(viewModel.uiState.value.evaluation)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun settingUpTheDemoGroupShowsItsInviteCode() = runTest {
        val viewModel = viewModel()

        viewModel.onSetUpDemoGroup()

        assertEquals(DemoGroup.Ready("ABC234"), viewModel.uiState.value.demoGroup)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun aDemoGroupFailureShowsItsMessage() = runTest {
        demoGroup = Result.failure(RemoteError(RemoteError.Kind.NETWORK))
        val viewModel = viewModel()

        viewModel.onSetUpDemoGroup()

        val message = RemoteError(RemoteError.Kind.NETWORK).messageRes
        assertEquals(DemoGroup.Failed(message), viewModel.uiState.value.demoGroup)
    }
}
