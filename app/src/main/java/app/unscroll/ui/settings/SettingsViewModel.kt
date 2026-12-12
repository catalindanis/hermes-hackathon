package app.unscroll.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class SettingsUiState(val isLoading: Boolean = true)

/** Replace the default [source] with the real data when the screen gets content. */
class SettingsViewModel(source: Flow<SettingsUiState> = flowOf(SettingsUiState(isLoading = false))) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> =
        source.stateIn(viewModelScope, SharingStarted.Lazily, SettingsUiState())
}
