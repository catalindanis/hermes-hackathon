package app.unscroll.ui.groups

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun GroupDetailScreen(groupId: String, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.group_title),
        modifier = modifier,
        body = stringResource(R.string.group_body, groupId)
    )
}
