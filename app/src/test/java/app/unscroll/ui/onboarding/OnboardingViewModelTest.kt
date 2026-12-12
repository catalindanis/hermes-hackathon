package app.unscroll.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import app.unscroll.data.local.FakeSettingsStore
import app.unscroll.data.local.UserSettings
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val store = FakeSettingsStore()

    // 23:30 UTC is already the next day two hours east.
    private val clock = FakeClock(Instant.parse("2026-03-02T23:30:00Z"), ZoneId.of("UTC+02:00"))
    private var permissions = PermissionState(usageAccess = false, overlay = false, notifications = false)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        OnboardingViewModel(listOf("a.b", "c.d"), store, clock, { permissions }, savedState)

    @Test
    fun goesThroughTheThreeStepsAndBack() {
        val viewModel = viewModel()
        fun step() = viewModel.uiState.value.step

        assertEquals(OnboardingStep.PROMISE, step())
        viewModel.back()
        assertEquals(OnboardingStep.PROMISE, step())
        viewModel.next()
        assertEquals(OnboardingStep.PERMISSIONS, step())
        viewModel.next()
        assertEquals(OnboardingStep.DEFAULTS, step())
        viewModel.next()
        assertEquals(OnboardingStep.DEFAULTS, step())
        viewModel.back()
        assertEquals(OnboardingStep.PERMISSIONS, step())
    }

    @Test
    fun keepsTheStepAcrossProcessDeath() {
        val savedState = SavedStateHandle()
        viewModel(savedState).next()

        assertEquals(OnboardingStep.PERMISSIONS, viewModel(savedState).uiState.value.step)
    }

    @Test
    fun readsPermissionsAgainWhenAsked() {
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.permissions.allGranted)

        permissions = PermissionState(usageAccess = true, overlay = true, notifications = true)
        viewModel.refreshPermissions()

        assertTrue(viewModel.uiState.value.permissions.allGranted)
    }

    @Test
    fun finishesWithDefaultsWhenEverythingIsSkipped() {
        val viewModel = viewModel()
        viewModel.next()
        viewModel.next()

        viewModel.finish()

        assertEquals(UserSettings(LocalDate.of(2026, 3, 3), setOf("a.b", "c.d"), hobbyId = null), store.settings.value)
    }

    @Test
    fun savesTheChosenAppsAndHobby() {
        val viewModel = viewModel()
        viewModel.setTargetSelected("a.b", false)
        viewModel.chooseHobby(Hobby.DRAWING)

        viewModel.finish()

        assertEquals(UserSettings(LocalDate.of(2026, 3, 3), setOf("c.d"), "drawing"), store.settings.value)
    }

    @Test
    fun choosingTheSameHobbyAgainClearsIt() {
        val viewModel = viewModel()

        viewModel.chooseHobby(Hobby.MUSIC)
        viewModel.chooseHobby(Hobby.COOKING)
        assertEquals(Hobby.COOKING, viewModel.uiState.value.hobby)

        viewModel.chooseHobby(Hobby.COOKING)
        assertNull(viewModel.uiState.value.hobby)
    }

    @Test
    fun savesOnlyOnce() {
        val viewModel = viewModel()

        viewModel.finish()
        viewModel.finish()

        assertEquals(1, store.saves)
    }

    @Test
    fun aFailedSaveCanBeTriedAgain() {
        val viewModel = viewModel()
        store.failWrites = true
        viewModel.finish()
        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.isSaving)

        store.failWrites = false
        viewModel.finish()

        assertEquals(1, store.saves)
        assertFalse(viewModel.uiState.value.saveFailed)
    }
}
