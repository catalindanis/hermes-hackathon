package app.unscroll.ui.settings

import app.unscroll.data.local.Settings
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val settings = MutableStateFlow(
        Settings(
            installDate = null,
            targetPackages = emptySet(),
            hobby = null,
            demoMode = false,
            configOverrides = emptyMap()
        )
    )
    private var enables = 0
    private var disables = 0
    private var enable: suspend () -> Unit = { enables++ }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SettingsViewModel(settings, { enable() }, { disables++ })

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

        settings.value = settings.value.copy(demoMode = true)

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
}
