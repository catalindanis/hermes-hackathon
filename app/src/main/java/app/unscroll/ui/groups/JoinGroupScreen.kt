package app.unscroll.ui.groups

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun JoinGroupScreen(inviteCode: String, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.join_title),
        modifier = modifier,
        body = stringResource(R.string.join_body, inviteCode)
    )
}
