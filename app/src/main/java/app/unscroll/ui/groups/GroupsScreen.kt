package app.unscroll.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.remote.model.Group

@Composable
fun GroupsScreen(
    uiState: GroupsUiState,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isLoading) {
        Loading(modifier)
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.tab_groups)) }
        uiState.error?.let { error -> item { ErrorMessage(error, onRetry = onRetry.takeIf { uiState.canEnter }) } }
        if (uiState.groups.isEmpty() && uiState.error == null) {
            item { Text(stringResource(R.string.groups_empty), style = MaterialTheme.typography.bodyLarge) }
        }
        items(uiState.groups, key = { it.id }) { GroupCard(it, onOpen) }
        if (uiState.canEnter) {
            item {
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.groups_create))
                }
            }
            item {
                OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.groups_join_with_code))
                }
            }
        }
    }
}

@Composable
private fun GroupCard(group: Group, onOpen: (String) -> Unit) {
    Card(onClick = { onOpen(group.id) }, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = group.title(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(16.dp)
        )
    }
}

/** "Night Owls 🦉", or only the name when the group has no emoji. */
internal fun Group.title(): String = listOfNotNull(name, emoji).joinToString(" ")
