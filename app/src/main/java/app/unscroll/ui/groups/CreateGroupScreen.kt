package app.unscroll.ui.groups

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.unscroll.R

@Composable
fun CreateGroupScreen(
    uiState: GroupEntryUiState,
    onPersonNameChange: (String) -> Unit,
    onPersonEmojiChange: (String) -> Unit,
    onGroupNameChange: (String) -> Unit,
    onGroupEmojiChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onEntered: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    EntryForm(
        uiState = uiState,
        title = stringResource(R.string.create_group_title),
        action = stringResource(R.string.create_group_action),
        onSubmit = onSubmit,
        onRetry = onRetry,
        onEntered = onEntered,
        modifier = modifier
    ) {
        OutlinedTextField(
            value = uiState.groupName,
            onValueChange = onGroupNameChange,
            label = { Text(stringResource(R.string.create_group_name_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth()
        )
        EmojiPicker(
            label = stringResource(R.string.create_group_emoji_label),
            emojis = GROUP_EMOJIS,
            selected = uiState.groupEmoji,
            onSelect = onGroupEmojiChange
        )
        if (uiState.needsProfile) {
            ProfileFields(uiState, onPersonNameChange, onPersonEmojiChange)
        }
    }
}
