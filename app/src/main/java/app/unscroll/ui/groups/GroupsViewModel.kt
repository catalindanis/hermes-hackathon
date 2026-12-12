package app.unscroll.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.toRemoteError
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GroupsUiState(
    val isLoading: Boolean = true,
    val groups: List<Group> = emptyList(),
    val error: RemoteError? = null
) {
    /** Without a server there is nothing to create or join. */
    val canEnter: Boolean get() = !isLoading && error?.kind != RemoteError.Kind.OFFLINE
}

class GroupsViewModel(private val data: GroupsData) : ViewModel() {
    private val state = MutableStateFlow(GroupsUiState())
    val uiState: StateFlow<GroupsUiState> = state.asStateFlow()
    private var loading: Job? = null

    /** Call when the screen comes to the front, and to retry. A failure keeps the groups already shown. */
    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch {
            data.myGroups().fold(
                onSuccess = { state.value = GroupsUiState(isLoading = false, groups = it) },
                onFailure = { error -> state.update { it.copy(isLoading = false, error = error.toRemoteError()) } }
            )
        }
    }
}

fun groupsViewModelFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
    initializer { GroupsViewModel(groupsData(container)) }
}

internal fun groupsData(container: AppContainer): GroupsData =
    RemoteGroupsData(container.groupRepository, container.goalRepository, container.profileRepository)
