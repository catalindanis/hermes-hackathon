package app.unscroll.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class GroupsUiState(val isLoading: Boolean = true)

/** Replace the default [source] with the real data when the screen gets content. */
class GroupsViewModel(source: Flow<GroupsUiState> = flowOf(GroupsUiState(isLoading = false))) : ViewModel() {
    val uiState: StateFlow<GroupsUiState> =
        source.stateIn(viewModelScope, SharingStarted.Lazily, GroupsUiState())
}
