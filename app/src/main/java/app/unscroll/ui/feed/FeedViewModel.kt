package app.unscroll.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.FeedRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.ReactionKind
import app.unscroll.data.remote.toRemoteError
import app.unscroll.engine.time.Clock
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the feed screen reads and writes. A failure carries a `RemoteError`. Tests use a fake. */
interface FeedData {
    fun feed(groupId: String): Flow<Result<List<FeedItem>>>
    fun refresh()
    suspend fun react(eventId: Long, kind: ReactionKind): Result<Unit>
    suspend fun unreact(eventId: Long, kind: ReactionKind): Result<Unit>
    suspend fun encourage(groupId: String, toUserId: String, templateKey: String): Result<Unit>
}

class RemoteFeedData(private val feed: FeedRepository) : FeedData {
    override fun feed(groupId: String) = feed.feed(groupId)

    override fun refresh() = feed.refresh()

    override suspend fun react(eventId: Long, kind: ReactionKind) = feed.react(eventId, kind)

    override suspend fun unreact(eventId: Long, kind: ReactionKind) = feed.unreact(eventId, kind)

    override suspend fun encourage(groupId: String, toUserId: String, templateKey: String) =
        feed.encourage(groupId, toUserId, templateKey)
}

data class FeedUiState(
    val isLoading: Boolean = true,
    /** Newest first. */
    val items: List<FeedItem> = emptyList(),
    val loadError: RemoteError? = null,
    /** A reaction or an encouragement that did not go through. */
    val actionError: RemoteError? = null,
    /** The person's goal results today go out without their name. */
    val hideNameToday: Boolean = false,
    val hideNameFailed: Boolean = false,
    /** Members cheered on from this screen, so the button can say it was sent. */
    val encouraged: Set<String> = emptySet()
)

/**
 * The group's bot feed with its reactions, Encourage and "Hide my name today". [clock] gives the day the goal
 * results are sent for, so it is the same clock the goal evaluator uses.
 */
class FeedViewModel(
    private val groupId: String,
    private val data: FeedData,
    private val settings: SettingsStore,
    private val clock: Clock
) : ViewModel() {
    private val state = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            data.feed(groupId).collect { result ->
                result.fold(
                    onSuccess = { items ->
                        state.update { it.copy(isLoading = false, items = items, loadError = null) }
                    },
                    // What is already shown stays.
                    onFailure = { error ->
                        state.update { it.copy(isLoading = false, loadError = error.toRemoteError()) }
                    }
                )
            }
        }
        viewModelScope.launch {
            settings.settings.collect { saved ->
                state.update { it.copy(hideNameToday = saved.hiddenNameDay == today()) }
            }
        }
    }

    /** Reads the feed again, for a retry. */
    fun refresh() = data.refresh()

    /** Adds the person's [kind] reaction to [item], or takes it back if it is there. */
    fun toggleReaction(item: FeedItem, kind: ReactionKind) {
        viewModelScope.launch {
            val result = if (kind in item.reactions.mine) data.unreact(item.id, kind) else data.react(item.id, kind)
            state.update { it.copy(actionError = result.exceptionOrNull()?.toRemoteError()) }
        }
    }

    /** Sends a friendly, predefined cheer to [userId]. */
    fun encourage(userId: String) {
        if (userId in state.value.encouraged) return
        viewModelScope.launch {
            data.encourage(groupId, userId, ENCOURAGE_KEY).fold(
                onSuccess = { state.update { it.copy(encouraged = it.encouraged + userId, actionError = null) } },
                onFailure = { error -> state.update { it.copy(actionError = error.toRemoteError()) } }
            )
        }
    }

    /** Today's goal results go out without the person's name, or with it again. */
    fun setHideNameToday(hide: Boolean) {
        viewModelScope.launch {
            val saved = try {
                settings.setHiddenNameDay(if (hide) today() else null)
                true
            } catch (e: IOException) {
                false
            }
            state.update { it.copy(hideNameFailed = !saved) }
        }
    }

    private fun today(): LocalDate = clock.now().atZone(clock.zone).toLocalDate()

    companion object {
        /** The one cheer the app sends; the friend's app turns the key into text. */
        const val ENCOURAGE_KEY = "keep_going"
    }
}

fun feedViewModelFactory(container: AppContainer, groupId: String): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        FeedViewModel(groupId, RemoteFeedData(container.feedRepository), container.settingsStore, container.clock)
    }
}
