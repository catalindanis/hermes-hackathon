package app.unscroll.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dataStore = InMemoryDataStore()
    private val store = SettingsStore(dataStore, defaultTargets = setOf("a.b", "c.d"))

    // 23:30 UTC is already the next day two hours east.
    private val clock = FakeClock(Instant.parse("2026-03-02T23:30:00Z"), ZoneId.of("UTC+02:00"))
    private var permissions = PermissionState(usageAccess = false, overlay = false, notifications = false)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        OnboardingViewModel(listOf("a.b", "c.d"), store, clock, { permissions }, savedState)

    private fun saved() = runBlocking { store.settings.first() }

    @Test
    fun goesThroughTheStepsAndBack() {
        val viewModel = viewModel()
        fun step() = viewModel.uiState.value.step

        assertEquals(OnboardingStep.PROMISE, step())
        viewModel.back()
        assertEquals(OnboardingStep.PROMISE, step())
        val forward = mutableListOf<OnboardingStep>()
        repeat(OnboardingStep.entries.size) {
            viewModel.next()
            forward += step()
        }
        assertEquals(
            listOf(
                OnboardingStep.PERMISSIONS,
                OnboardingStep.APPS,
                OnboardingStep.HOBBY,
                OnboardingStep.DONE,
                OnboardingStep.DONE
            ),
            forward
        )
        viewModel.back()
        assertEquals(OnboardingStep.HOBBY, step())
    }

    @Test
    fun aStepNameFromAnOlderVersionStartsAgain() {
        val savedState = SavedStateHandle(mapOf("step" to "DEFAULTS"))

        assertEquals(OnboardingStep.PROMISE, viewModel(savedState).uiState.value.step)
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

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertEquals(setOf("a.b", "c.d"), saved().targetPackages)
        assertNull(saved().hobby)
    }

    @Test
    fun savesTheChosenAppsAndHobby() {
        val viewModel = viewModel()
        viewModel.setTargetSelected("a.b", false)
        viewModel.chooseHobby(Hobby.DRAWING)

        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertEquals(setOf("c.d"), saved().targetPackages)
        assertEquals("drawing", saved().hobby)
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
    fun untickingEveryAppSavesNoApps() {
        val viewModel = viewModel()
        viewModel.setTargetSelected("a.b", false)
        viewModel.setTargetSelected("c.d", false)

        viewModel.finish()

        // Not the defaults the store falls back to when nothing was chosen.
        assertEquals(emptySet(), saved().targetPackages)
    }

    @Test
    fun savesOnlyOnce() {
        val viewModel = viewModel()

        viewModel.finish()
        val writes = dataStore.writes
        viewModel.finish()

        assertEquals(writes, dataStore.writes)
    }

    @Test
    fun aFailedSaveCanBeTriedAgain() {
        val viewModel = viewModel()
        dataStore.failWrites = true
        viewModel.finish()
        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.isSaving)

        assertNull(saved().installDate)

        dataStore.failWrites = false
        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertFalse(viewModel.uiState.value.saveFailed)
    }
}
