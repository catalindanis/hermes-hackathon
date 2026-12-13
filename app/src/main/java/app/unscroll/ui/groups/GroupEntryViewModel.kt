package app.unscroll.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.toRemoteError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EntryMode { CREATE, JOIN }

/** Each one is drawn as an icon in the group screens (see `GroupIcon`). */
val GROUP_EMOJIS = listOf("🦉", "🌙", "☀️", "🌱", "⚡", "⭐")
val PERSON_EMOJIS = listOf("🦊", "🐼", "🦁", "🐸", "🐙", "🦄", "🐝", "🐧")

private const val GROUP_NAME_MAX = 40

// Leaves room for the emoji and the space in front, within the profile's 40 characters.
private const val PERSON_NAME_MAX = 30
private const val CODE_LENGTH = 6

data class GroupEntryUiState(
    val mode: EntryMode,
    val isLoading: Boolean = true,
    /** The profile could not be read, so it isn't known whether to ask for a name. */
    val profileFailed: Boolean = false,
    val needsProfile: Boolean = false,
    val personName: String = "",
    val personEmoji: String = PERSON_EMOJIS.first(),
    val groupName: String = "",
    val groupEmoji: String = GROUP_EMOJIS.first(),
    val code: String = "",
    val submitting: Boolean = false,
    val error: RemoteError? = null,
    /** Set once the group is created or joined: the screen moves on. */
    val enteredGroupId: String? = null
) {
    private val canEnter: Boolean
        get() = !isLoading &&
            !profileFailed &&
            !submitting &&
            enteredGroupId == null &&
            (!needsProfile || personName.isNotBlank())

    val canCreate: Boolean get() = canEnter && groupName.isNotBlank()

    val canJoin: Boolean get() = canEnter && code.isNotBlank()

    val canSubmit: Boolean
        get() = when (mode) {
            EntryMode.CREATE -> canCreate
            EntryMode.JOIN -> canJoin
        }
}

/** Creating or joining a group. The first time, it also asks who the person is, so friends can tell members apart. */
class GroupEntryViewModel(mode: EntryMode, private val data: GroupsData, initialCode: String = "") : ViewModel() {
    private val state = MutableStateFlow(GroupEntryUiState(mode = mode, code = cleanCode(initialCode)))
    val uiState: StateFlow<GroupEntryUiState> = state.asStateFlow()

    init {
        loadProfile()
    }

    /** Also the retry when reading the profile failed. */
    fun loadProfile() {
        state.update { it.copy(isLoading = true, profileFailed = false, error = null) }
        viewModelScope.launch {
            data.displayName().fold(
                onSuccess = { name ->
                    state.update { it.copy(isLoading = false, needsProfile = name.isNullOrBlank()) }
                },
                onFailure = { error ->
                    state.update { it.copy(isLoading = false, profileFailed = true, error = error.toRemoteError()) }
                }
            )
        }
    }

    fun onPersonNameChange(name: String) = state.update { it.copy(personName = name.limited(PERSON_NAME_MAX)) }

    fun onPersonEmojiChange(emoji: String) = state.update { it.copy(personEmoji = emoji) }

    fun onGroupNameChange(name: String) =
        state.update { it.copy(groupName = name.limited(GROUP_NAME_MAX), error = null) }

    fun onGroupEmojiChange(emoji: String) = state.update { it.copy(groupEmoji = emoji) }

    fun onCodeChange(code: String) = state.update { it.copy(code = cleanCode(code), error = null) }

    /** Creates the group, on a screen that offers both. */
    fun create() = submitAs(EntryMode.CREATE)

    /** Joins by the code, on a screen that offers both. */
    fun join() = submitAs(EntryMode.JOIN)

    private fun submitAs(mode: EntryMode) {
        if (state.value.submitting) return
        state.update { it.copy(mode = mode, error = null) }
        submit()
    }

    fun submit() {
        val form = state.value
        if (!form.canSubmit) return
        state.value = form.copy(submitting = true, error = null)
        viewModelScope.launch {
            enter(form).fold(
                onSuccess = { id -> state.update { it.copy(submitting = false, enteredGroupId = id) } },
                onFailure = { error ->
                    state.update { it.copy(submitting = false, error = error.toRemoteError()) }
                }
            )
        }
    }

    private suspend fun enter(form: GroupEntryUiState): Result<String> {
        if (form.needsProfile) {
            // Saved first, so the group never shows a member without a name.
            data.setDisplayName("${form.personEmoji} ${form.personName.trim()}")
                .onFailure { return Result.failure(it) }
        }
        return when (form.mode) {
            EntryMode.CREATE -> data.createGroup(form.groupName, form.groupEmoji).map { it.id }
            EntryMode.JOIN -> data.joinGroup(form.code)
        }
    }
}

/**
 * Upper case without separators. A pasted invite link is reduced to its code. Group codes and referral codes share the
 * alphabet and length, so the onboarding invite field uses it too.
 */
internal fun cleanCode(input: String): String = input.trim()
    .substringAfterLast('/')
    .filter { it.isLetterOrDigit() }
    .uppercase()
    .take(CODE_LENGTH)

// Never cuts an emoji in half.
private fun String.limited(max: Int): String {
    val cut = take(max)
    return if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
}

fun groupEntryViewModelFactory(
    container: AppContainer,
    mode: EntryMode,
    initialCode: String = ""
): ViewModelProvider.Factory = viewModelFactory {
    initializer { GroupEntryViewModel(mode, groupsData(container), initialCode) }
}
