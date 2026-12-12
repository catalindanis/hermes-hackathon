package app.unscroll.ui.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.remote.RemoteError
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.ScreenTitle
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.TabBarClearance
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollTextField
import app.unscroll.ui.theme.UnscrollColors

/** What the start screen can do. */
class GroupStartActions(
    val onPersonNameChange: (String) -> Unit,
    val onPersonEmojiChange: (String) -> Unit,
    val onCodeChange: (String) -> Unit,
    val onGroupNameChange: (String) -> Unit,
    val onGroupEmojiChange: (String) -> Unit,
    val onJoin: () -> Unit,
    val onCreate: () -> Unit,
    val onRetry: () -> Unit,
    val onEntered: (String) -> Unit
)

/**
 * Join a group with a code, or start one. The first time it also asks the person's name, so friends can tell
 * members apart. [onBack] is null when this is the Group tab itself.
 */
@Composable
fun GroupStartScreen(
    uiState: GroupEntryUiState,
    maxMembers: Int,
    actions: GroupStartActions,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null
) {
    LaunchedEffect(uiState.enteredGroupId) { uiState.enteredGroupId?.let(actions.onEntered) }
    Column(modifier.fillMaxSize()) {
        if (onBack != null) BackBar(onBack)
        if (uiState.isLoading) {
            LoadingScreen()
            return@Column
        }
        Column(
            // The keyboard must not hide the buttons for good.
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ScreenTitle(stringResource(R.string.group_start_title))
            Text(
                stringResource(R.string.group_start_body, maxMembers),
                style = MaterialTheme.typography.bodyLarge,
                color = UnscrollColors.Body
            )
            if (uiState.profileFailed) {
                uiState.error?.let { error ->
                    // A build without a server stays without one: nothing to retry.
                    ErrorMessage(error, onRetry = actions.onRetry.takeIf { error.kind != RemoteError.Kind.OFFLINE })
                }
                return@Column
            }
            if (uiState.needsProfile) YouCard(uiState, actions)
            JoinCard(uiState, actions)
            OrDivider()
            CreateCard(uiState, actions)
            if (onBack == null) Spacer(Modifier.height(TabBarClearance))
        }
    }
}

@Composable
private fun YouCard(uiState: GroupEntryUiState, actions: GroupStartActions) {
    UnscrollCard(spacing = 12.dp) {
        SectionLabel(stringResource(R.string.group_start_you_title))
        UnscrollTextField(
            value = uiState.personName,
            onValueChange = actions.onPersonNameChange,
            label = stringResource(R.string.profile_name_label),
            supportingText = stringResource(R.string.profile_name_hint),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
        )
        PersonEmojiPicker(uiState.personEmoji, actions.onPersonEmojiChange)
    }
}

@Composable
private fun JoinCard(uiState: GroupEntryUiState, actions: GroupStartActions) {
    UnscrollCard(spacing = 12.dp) {
        Text(stringResource(R.string.group_start_join_title), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UnscrollTextField(
                value = uiState.code,
                onValueChange = actions.onCodeChange,
                label = stringResource(R.string.join_code_label),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false
                ),
                modifier = Modifier.weight(1f)
            )
            PrimaryButton(
                stringResource(R.string.group_start_join),
                actions.onJoin,
                enabled = uiState.canJoin,
                busy = uiState.submitting && uiState.mode == EntryMode.JOIN,
                height = 52.dp,
                modifier = Modifier.width(96.dp).padding(top = 6.dp)
            )
        }
        if (uiState.mode == EntryMode.JOIN) uiState.error?.let { ErrorMessage(it) }
    }
}

@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).height(2.dp).background(UnscrollColors.OutlineSoft))
        Text(
            stringResource(R.string.group_start_or),
            style = MaterialTheme.typography.titleSmall,
            color = UnscrollColors.Label
        )
        Box(Modifier.weight(1f).height(2.dp).background(UnscrollColors.OutlineSoft))
    }
}

@Composable
private fun CreateCard(uiState: GroupEntryUiState, actions: GroupStartActions) {
    UnscrollCard(spacing = 12.dp) {
        Text(stringResource(R.string.group_start_create_title), style = MaterialTheme.typography.titleSmall)
        UnscrollTextField(
            value = uiState.groupName,
            onValueChange = actions.onGroupNameChange,
            label = stringResource(R.string.create_group_name_label),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
        )
        Text(
            stringResource(R.string.group_icon_label),
            style = MaterialTheme.typography.bodySmall,
            color = UnscrollColors.Label
        )
        GroupIconPicker(uiState.groupEmoji, actions.onGroupEmojiChange)
        if (uiState.mode == EntryMode.CREATE) uiState.error?.let { ErrorMessage(it) }
        PrimaryButton(
            stringResource(R.string.create_group_action),
            actions.onCreate,
            enabled = uiState.canCreate,
            busy = uiState.submitting && uiState.mode == EntryMode.CREATE,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
