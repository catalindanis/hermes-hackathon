package app.unscroll.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun SettingsScreen(uiState: SettingsUiState, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.tab_settings),
        modifier = modifier,
        isLoading = uiState.isLoading
    )
}
