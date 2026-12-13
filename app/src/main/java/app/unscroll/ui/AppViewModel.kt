package app.unscroll.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.local.Settings
import app.unscroll.engine.access.AccessState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the whole app shows. [LOADING] lasts until the settings and the access gate are read. [LOCKED] is the paywall:
 * the free days are used up and there is no Plus (ADR 0007).
 */
enum class AppState { LOADING, ONBOARDING, READY, LOCKED }

class AppViewModel(
    settings: Flow<Settings>,
    access: Flow<AccessState>,
    /** Asks the server for Plus, so the phone's copy is current. A failure keeps the copy. */
    refreshPlus: suspend () -> Unit,
    private val hasUsageAccess: () -> Boolean,
    private val startMonitor: () -> Unit
) : ViewModel() {
    val state: StateFlow<AppState> = combine(settings, access) { saved, gate ->
        when {
            saved.installDate == null -> AppState.ONBOARDING
            gate.allowed -> AppState.READY
            else -> AppState.LOCKED
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppState.LOADING)

    init {
        // Once when the app starts, and again each time the paywall opens.
        viewModelScope.launch { refreshPlus() }
        viewModelScope.launch { state.filter { it == AppState.LOCKED }.collect { refreshPlus() } }
    }

    /**
     * Call each time the app is in front. It starts the monitor after onboarding, and again after a reboot or
     * once usage access is granted. Without usage access the monitor would see nothing, so it stays off.
     */
    fun onAppInFront() {
        if (state.value == AppState.READY && hasUsageAccess()) startMonitor()
    }
}
