package app.unscroll.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.local.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the whole app shows. [LOADING] lasts until the settings are read. */
enum class AppState { LOADING, ONBOARDING, READY }

class AppViewModel(
    settings: Flow<UserSettings>,
    private val hasUsageAccess: () -> Boolean,
    private val startMonitor: () -> Unit
) : ViewModel() {
    val state: StateFlow<AppState> = settings
        .map { if (it.installDate == null) AppState.ONBOARDING else AppState.READY }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppState.LOADING)

    /**
     * Call each time the app is in front. It starts the monitor after onboarding, and again after a reboot or
     * once usage access is granted. Without usage access the monitor would see nothing, so it stays off.
     */
    fun onAppInFront() {
        if (state.value == AppState.READY && hasUsageAccess()) startMonitor()
    }
}
