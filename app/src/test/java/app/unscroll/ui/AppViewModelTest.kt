package app.unscroll.ui

import app.unscroll.data.local.Settings
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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

    private fun viewModel() = AppViewModel(settings, { usageAccess }, { starts++ })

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
