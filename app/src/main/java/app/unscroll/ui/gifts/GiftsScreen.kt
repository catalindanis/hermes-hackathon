package app.unscroll.ui.gifts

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

/** A placeholder for the unlocked gifts screen, which #80 replaces. */
@Composable
fun GiftsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.gifts_title))
        StatusText(stringResource(R.string.placeholder_coming_soon), Modifier.padding(20.dp))
    }
}

/** A placeholder for redeeming [code] (empty when typed in), which #80 replaces. */
@Composable
fun GiftRedeemScreen(code: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.gift_redeem_title))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (code.isNotBlank()) StatusText(stringResource(R.string.gift_redeem_code, code))
            StatusText(stringResource(R.string.placeholder_coming_soon))
        }
    }
}
