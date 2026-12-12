package app.unscroll.ui.quests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class QuestsUiState(val isLoading: Boolean = true)

/** Replace the default [source] with the real data when the screen gets content. */
class QuestsViewModel(source: Flow<QuestsUiState> = flowOf(QuestsUiState(isLoading = false))) : ViewModel() {
    val uiState: StateFlow<QuestsUiState> =
        source.stateIn(viewModelScope, SharingStarted.Lazily, QuestsUiState())
}
