package app.unscroll.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class TodayUiState(val isLoading: Boolean = true)

/** Replace the default [source] with the real data when the screen gets content. */
class TodayViewModel(source: Flow<TodayUiState> = flowOf(TodayUiState(isLoading = false))) : ViewModel() {
    val uiState: StateFlow<TodayUiState> =
        source.stateIn(viewModelScope, SharingStarted.Lazily, TodayUiState())
}
