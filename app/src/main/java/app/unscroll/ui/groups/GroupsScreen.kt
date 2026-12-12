package app.unscroll.ui.groups

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun GroupsScreen(uiState: GroupsUiState, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.tab_groups),
        modifier = modifier,
        isLoading = uiState.isLoading
    )
}
