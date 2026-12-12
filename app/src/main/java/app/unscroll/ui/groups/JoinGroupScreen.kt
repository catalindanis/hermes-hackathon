package app.unscroll.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.remote.RemoteError

@Composable
fun JoinGroupScreen(
    uiState: GroupEntryUiState,
    onPersonNameChange: (String) -> Unit,
    onPersonEmojiChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onEntered: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    EntryForm(
        uiState = uiState,
        title = stringResource(R.string.join_title),
        action = stringResource(R.string.join_action),
        onSubmit = onSubmit,
        onRetry = onRetry,
        onEntered = onEntered,
        modifier = modifier
    ) {
        OutlinedTextField(
            value = uiState.code,
            onValueChange = onCodeChange,
            label = { Text(stringResource(R.string.join_code_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (uiState.needsProfile) {
            ProfileFields(uiState, onPersonNameChange, onPersonEmojiChange)
        }
    }
}

/** The person's own name and emoji, asked only the first time. */
@Composable
internal fun ProfileFields(
    uiState: GroupEntryUiState,
    onPersonNameChange: (String) -> Unit,
    onPersonEmojiChange: (String) -> Unit
) {
    OutlinedTextField(
        value = uiState.personName,
        onValueChange = onPersonNameChange,
        label = { Text(stringResource(R.string.profile_name_label)) },
        supportingText = { Text(stringResource(R.string.profile_name_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth()
    )
    EmojiPicker(
        label = stringResource(R.string.profile_emoji_label),
        emojis = PERSON_EMOJIS,
        selected = uiState.personEmoji,
        onSelect = onPersonEmojiChange
    )
}

/** What creating and joining share: the title, the fields, the failure and the button. */
@Composable
internal fun EntryForm(
    uiState: GroupEntryUiState,
    title: String,
    action: String,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onEntered: (String) -> Unit,
    modifier: Modifier = Modifier,
    fields: @Composable () -> Unit
) {
    LaunchedEffect(uiState.enteredGroupId) { uiState.enteredGroupId?.let(onEntered) }
    if (uiState.isLoading) {
        Loading(modifier)
        return
    }
    Column(
        // The keyboard must not hide the button for good.
        modifier = modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenTitle(title)
        if (uiState.profileFailed) {
            uiState.error?.let { error ->
                // A build without a server stays without one: nothing to retry.
                ErrorMessage(error, onRetry = onRetry.takeIf { error.kind != RemoteError.Kind.OFFLINE })
            }
            return@Column
        }
        fields()
        uiState.error?.let { ErrorMessage(it) }
        Button(
            onClick = onSubmit,
            enabled = uiState.canSubmit,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            if (uiState.submitting) CircularProgressIndicator() else Text(action)
        }
    }
}
