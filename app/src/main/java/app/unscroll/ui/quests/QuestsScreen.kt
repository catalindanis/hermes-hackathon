package app.unscroll.ui.quests

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun QuestsScreen(uiState: QuestsUiState, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.tab_quests),
        modifier = modifier,
        isLoading = uiState.isLoading
    )
}
