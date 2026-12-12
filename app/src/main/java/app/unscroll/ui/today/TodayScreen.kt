package app.unscroll.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun TodayScreen(uiState: TodayUiState, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.tab_today),
        modifier = modifier,
        isLoading = uiState.isLoading
    )
}
