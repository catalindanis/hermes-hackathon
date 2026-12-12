package app.unscroll.ui.invite

import androidx.compose.foundation.layout.Arrangement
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

/**
 * A placeholder for the invite screen, which #80 replaces. [openedFromLink] is true when an invite link opened it
 * after onboarding, where a code can no longer be used (ADR 0007), so it says so.
 */
@Composable
fun InviteScreen(onBack: () -> Unit, modifier: Modifier = Modifier, openedFromLink: Boolean = false) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.invite_title))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (openedFromLink) StatusText(stringResource(R.string.invite_link_after_onboarding))
            StatusText(stringResource(R.string.placeholder_coming_soon))
        }
    }
}
