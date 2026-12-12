package app.unscroll.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.local.Settings
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val isLoading: Boolean = true,
    /** The Demo section is hidden until the version label is tapped, or while demo mode is on. */
    val showDemo: Boolean = false,
    val demoMode: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false
)

class SettingsViewModel(
    settings: Flow<Settings>,
    private val enableDemo: suspend () -> Unit,
    private val disableDemo: suspend () -> Unit,
    private val logFailure: (Exception) -> Unit = {}
) : ViewModel() {
    private data class Local(val versionTaps: Int = 0, val busy: Boolean = false, val failed: Boolean = false)

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<SettingsUiState> =
        combine(settings, local) { saved, screen ->
            SettingsUiState(
                isLoading = false,
                showDemo = saved.demoMode || screen.versionTaps >= TAPS_TO_SHOW_DEMO,
                demoMode = saved.demoMode,
                busy = screen.busy,
                failed = screen.failed
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun onVersionTap() = local.update { it.copy(versionTaps = it.versionTaps + 1) }

    /** Turns demo mode on, or loads the sample data again when it is already on. */
    fun onEnableDemo() = runDemoAction(enableDemo)

    fun onDisableDemo() = runDemoAction(disableDemo)

    private fun runDemoAction(action: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            val failed = try {
                action()
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Storage errors come as different types; the screen only asks to try again.
                logFailure(e)
                true
            }
            local.update { it.copy(busy = false, failed = failed) }
        }
    }

    private companion object {
        const val TAPS_TO_SHOW_DEMO = 5
    }
}
