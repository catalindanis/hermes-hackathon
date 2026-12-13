package app.unscroll.ui.plus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.unscroll.AppContainer
import app.unscroll.BuildConfig
import app.unscroll.R
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.invite.InviteRoute
import app.unscroll.ui.nav.settingsViewModelFactory
import app.unscroll.ui.settings.DemoCard
import app.unscroll.ui.settings.SettingsViewModel
import app.unscroll.ui.settings.VersionLabel
import app.unscroll.ui.theme.UnscrollColors

private enum class PaywallPage { HOME, PLUS, INVITE }

/**
 * All that is left of the app while the access gate is locked (ADR 0007): what Plus keeps going, the Plus and invite
 * screens and, in demo mode or after five taps on the version, the demo controls.
 */
@Composable
fun PaywallRoute(container: AppContainer) {
    var page by rememberSaveable { mutableStateOf(PaywallPage.HOME) }
    val home = { page = PaywallPage.HOME }
    BackHandler(enabled = page != PaywallPage.HOME, onBack = home)

    Scaffold(containerColor = UnscrollColors.Cream) { padding ->
        val content = Modifier.padding(padding)
        when (page) {
            PaywallPage.PLUS -> PlusRoute(
                container,
                onBack = home,
                onOpenInvite = { page = PaywallPage.INVITE },
                modifier = content,
                key = "paywall"
            )
            PaywallPage.INVITE -> InviteRoute(container, onBack = home, modifier = content)
            PaywallPage.HOME -> PaywallHome(
                container,
                onOpenPlus = { page = PaywallPage.PLUS },
                onOpenInvite = { page = PaywallPage.INVITE },
                modifier = content
            )
        }
    }
}

@Composable
private fun PaywallHome(
    container: AppContainer,
    onOpenPlus: () -> Unit,
    onOpenInvite: () -> Unit,
    modifier: Modifier = Modifier
) {
    // The demo controls are the same as in Settings, with the same view model.
    val demo: SettingsViewModel = viewModel(key = "paywall", factory = settingsViewModelFactory(container))
    val demoState by demo.uiState.collectAsState()
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.paywall_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.paywall_body), style = MaterialTheme.typography.bodyLarge)
        PrimaryButton(stringResource(R.string.paywall_plus), onOpenPlus)
        SecondaryButton(stringResource(R.string.paywall_invite), onOpenInvite, modifier = Modifier.fillMaxWidth())
        if (demoState.showDemo) {
            DemoCard(
                demoState,
                onEnable = demo::onEnableDemo,
                onDisable = demo::onDisableDemo,
                onJumpToWeek = demo::onJumpToWeek,
                onEvaluateToday = demo::onEvaluateToday,
                onSetUpDemoGroup = demo::onSetUpDemoGroup
            )
        }
        VersionLabel(BuildConfig.VERSION_NAME, demo::onVersionTap)
    }
}
