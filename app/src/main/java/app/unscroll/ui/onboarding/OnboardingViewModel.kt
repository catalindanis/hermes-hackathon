package app.unscroll.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.time.Clock
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The screens, in order: welcome, the two switches, the apps, a hobby, and the plan. */
enum class OnboardingStep { PROMISE, PERMISSIONS, APPS, HOBBY, DONE }

data class PermissionState(val usageAccess: Boolean, val overlay: Boolean, val notifications: Boolean) {
    val allGranted: Boolean get() = usageAccess && overlay && notifications

    /** The two the cues need. Notifications are optional. */
    val needed: Boolean get() = usageAccess && overlay
}

data class TargetChoice(val packageName: String, val selected: Boolean)

data class OnboardingUiState(
    val step: OnboardingStep,
    val permissions: PermissionState,
    val targets: List<TargetChoice>,
    val hobby: Hobby? = null,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false
) {
    val selectedApps: Int get() = targets.count { it.selected }
}

class OnboardingViewModel(
    defaultTargets: List<String>,
    private val settings: SettingsStore,
    private val clock: Clock,
    private val readPermissions: () -> PermissionState,
    /** Keeps the step if Android ends the process while the person is in a settings screen. */
    private val savedState: SavedStateHandle = SavedStateHandle()
) : ViewModel() {
    private val state = MutableStateFlow(
        OnboardingUiState(
            // A name from an older version of the app (or none) starts at the beginning.
            step = OnboardingStep.entries.firstOrNull { it.name == savedState.get<String>(KEY_STEP) }
                ?: OnboardingStep.PROMISE,
            permissions = readPermissions(),
            targets = defaultTargets.distinct().map { TargetChoice(it, selected = true) }
        )
    )
    val uiState: StateFlow<OnboardingUiState> = state.asStateFlow()

    /** Also how a step is skipped: the screens decide what they ask for first; nothing here is required. */
    fun next() = moveBy(1)

    fun back() = moveBy(-1)

    private fun moveBy(offset: Int) {
        val steps = OnboardingStep.entries
        val step = steps[(state.value.step.ordinal + offset).coerceIn(steps.indices)]
        savedState[KEY_STEP] = step.name
        state.update { it.copy(step = step) }
    }

    /** Call when the app comes back to the front: permissions are granted outside it. */
    fun refreshPermissions() = state.update { it.copy(permissions = readPermissions()) }

    fun setTargetSelected(packageName: String, selected: Boolean) = state.update { current ->
        current.copy(
            targets = current.targets.map {
                if (it.packageName == packageName) it.copy(selected = selected) else it
            }
        )
    }

    /** Choosing the selected hobby again clears it. */
    fun chooseHobby(hobby: Hobby) = state.update { it.copy(hobby = hobby.takeIf { _ -> it.hobby != hobby }) }

    /** Saves the choices. The app leaves onboarding once the install date is stored. */
    fun finish() {
        val current = state.value
        if (current.isSaving) return
        state.update { it.copy(isSaving = true, saveFailed = false) }

        viewModelScope.launch {
            try {
                settings.setTargetPackages(current.targets.filter { it.selected }.map { it.packageName }.toSet())
                settings.setHobby(current.hobby?.id)
                // Last, because the install date is what marks onboarding as done.
                settings.ensureInstallDate(clock.now().atZone(clock.zone).toLocalDate())
            } catch (e: IOException) {
                state.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    private companion object {
        const val KEY_STEP = "step"
    }
}
