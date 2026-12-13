package app.unscroll.ui

import app.unscroll.data.local.Settings
import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val settings = MutableSharedFlow<Settings>()
    private var usageAccess = true
    private var starts = 0

    private val firstRun = Settings(
        installDate = null,
        targetPackages = emptySet(),
        hobby = null,
        demoMode = false,
        configOverrides = emptyMap()
    )
    private val done = firstRun.copy(installDate = LocalDate.of(2026, 3, 2))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val open = AccessState(allowed = true, AccessReason.FREE, freeDaysLeft = 28)
    private val locked = AccessState(allowed = false, AccessReason.LOCKED, freeDaysLeft = 0)
    private val access = MutableStateFlow(open)
    private var refreshes = 0

    private fun viewModel() = AppViewModel(settings, access, { refreshes++ }, { usageAccess }, { starts++ })

    @Test
    fun showsOnboardingUntilAnInstallDateIsStored() = runTest {
        val viewModel = viewModel()
        assertEquals(AppState.LOADING, viewModel.state.value)

        settings.emit(firstRun)
        assertEquals(AppState.ONBOARDING, viewModel.state.value)

        settings.emit(done)
        assertEquals(AppState.READY, viewModel.state.value)
    }

    @Test
    fun doesNotStartTheMonitorBeforeOnboardingIsDone() = runTest {
        val viewModel = viewModel()
        viewModel.onAppInFront()
        settings.emit(firstRun)
        viewModel.onAppInFront()

        assertEquals(0, starts)
    }

    @Test
    fun startsTheMonitorEachTimeTheAppIsInFront() = runTest {
        val viewModel = viewModel()
        settings.emit(done)

        viewModel.onAppInFront()
        viewModel.onAppInFront()

        assertEquals(2, starts)
    }

    @Test
    fun aLockedGateShowsThePaywallAndStartsNothing() = runTest {
        val viewModel = viewModel()
        access.value = locked
        settings.emit(done)

        viewModel.onAppInFront()

        assertEquals(AppState.LOCKED, viewModel.state.value)
        assertEquals(0, starts)
    }

    @Test
    fun unlockingBringsTheAppAndTheMonitorBack() = runTest {
        val viewModel = viewModel()
        access.value = locked
        settings.emit(done)

        access.value = open
        viewModel.onAppInFront()

        assertEquals(AppState.READY, viewModel.state.value)
        assertEquals(1, starts)
    }

    @Test
    fun refreshesPlusOnStartAndEachTimeThePaywallOpens() = runTest {
        viewModel()
        settings.emit(done)
        assertEquals(1, refreshes)

        access.value = locked
        assertEquals(2, refreshes)

        access.value = open
        access.value = locked
        assertEquals(3, refreshes)
    }

    @Test
    fun waitsForUsageAccessBeforeStartingTheMonitor() = runTest {
        usageAccess = false
        val viewModel = viewModel()
        settings.emit(done)
        viewModel.onAppInFront()
        assertEquals(0, starts)

        usageAccess = true
        viewModel.onAppInFront()

        assertEquals(1, starts)
    }
}
