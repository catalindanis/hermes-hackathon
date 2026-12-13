package app.unscroll.ui.invite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import app.unscroll.AppContainer

/**
 * Connects [InviteScreen] to its ViewModel. Used by the navigation graph and by the paywall, so the invite screen is
 * the same one from the mandarin card and while the access gate is locked.
 */
@Composable
fun InviteRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    openedFromLink: Boolean = false
) {
    val viewModel: InviteViewModel = viewModel(factory = inviteViewModelFactory(container))
    val uiState by viewModel.uiState.collectAsState()
    // The counts change while the person is away, so every return reads them again.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    InviteScreen(
        uiState,
        onBack = onBack,
        onRetry = viewModel::refresh,
        modifier = modifier,
        openedFromLink = openedFromLink
    )
}
