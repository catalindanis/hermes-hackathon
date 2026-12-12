package app.unscroll.ui.plus

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.StatusText

/** A placeholder for the Plus plans screen, which #79 replaces. */
@Composable
fun PlusScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.plus_title))
        StatusText(stringResource(R.string.placeholder_coming_soon), Modifier.padding(20.dp))
    }
}
