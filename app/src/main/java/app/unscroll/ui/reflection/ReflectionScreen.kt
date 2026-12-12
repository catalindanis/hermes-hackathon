package app.unscroll.ui.reflection

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun ReflectionScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(title = stringResource(R.string.reflection_title), modifier = modifier)
}
