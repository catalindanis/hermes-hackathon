package app.unscroll.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.sensing.Permissions
import app.unscroll.sensing.UsageMonitorService
import app.unscroll.ui.nav.Routes
import app.unscroll.ui.nav.UnscrollNavHost
import app.unscroll.ui.onboarding.OnboardingRoute
import app.unscroll.ui.onboarding.OnboardingViewModel
import app.unscroll.ui.onboarding.PermissionState
import app.unscroll.ui.plus.PaywallRoute
import app.unscroll.ui.theme.UnscrollColors

/**
 * Shows onboarding until it is done, then the app, or only the paywall while the access gate is locked. Onboarding sits
 * above the navigation graph, so most links that opened the app are handled once the graph exists. A referral link
 * (`clemio://invite/<code>`) is different: a code can be entered only in onboarding, so there it fills the invite field
 * and is consumed. [launchLink] is the link that started the activity (the graph reads that one itself after
 * onboarding); [newLink] arrived while it was open.
 */
@Composable
fun AppRoot(
    container: AppContainer,
    newLink: Uri?,
    onNewLinkHandled: () -> Unit,
    launchLink: Uri? = null,
    onLaunchLinkHandled: () -> Unit = {}
) {
    val context = container.context
    val appViewModel: AppViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                AppViewModel(
                    settings = container.settingsStore.settings,
                    access = container.accessGate.state,
                    refreshPlus = { container.plusRepository.refresh() },
                    hasUsageAccess = { Permissions.hasUsageAccess(context) },
                    startMonitor = { startMonitor(context) }
                )
            }
        }
    )
    val state by appViewModel.state.collectAsState()

    // Keyed on the state, so it also runs when onboarding finishes while the app is already in front.
    LifecycleResumeEffect(state) {
        appViewModel.onAppInFront()
        onPauseOrDispose {}
    }

    when (state) {
        AppState.LOADING -> Box(Modifier.fillMaxSize().background(UnscrollColors.Cream))
        AppState.ONBOARDING -> {
            val onboarding: OnboardingViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        OnboardingViewModel(
                            defaultTargets = container.config.targets.defaultPackages,
                            settings = container.settingsStore,
                            clock = container.clock,
                            plus = container.plusRepository,
                            readPermissions = {
                                PermissionState(
                                    usageAccess = Permissions.hasUsageAccess(context),
                                    overlay = Permissions.canDrawOverlays(context),
                                    notifications = Permissions.hasPostNotifications(context)
                                )
                            },
                            savedState = createSavedStateHandle()
                        )
                    }
                }
            )
            InviteLinkEffect(launchLink, onboarding::onInviteLink, onLaunchLinkHandled)
            InviteLinkEffect(newLink, onboarding::onInviteLink, onNewLinkHandled)
            OnboardingRoute(onboarding, planWeeks = container.config.plan.weeks)
        }
        AppState.READY -> UnscrollNavHost(container, newLink = newLink, onNewLinkHandled = onNewLinkHandled)
        // Links wait here: the app handles them once it is open again.
        AppState.LOCKED -> PaywallRoute(container)
    }
}

/** Hands the code of a referral [link] to onboarding and consumes the link. Any other link stays for the graph. */
@Composable
private fun InviteLinkEffect(link: Uri?, onCode: (String) -> Unit, onHandled: () -> Unit) {
    LaunchedEffect(link) {
        val code = link?.let { Routes.inviteCodeOf(it.toString()) } ?: return@LaunchedEffect
        onCode(code)
        onHandled()
    }
}

private fun startMonitor(context: Context) {
    try {
        UsageMonitorService.start(context)
    } catch (e: RuntimeException) {
        // Android can refuse to start a foreground service; the next time in front tries again.
        Log.w("AppRoot", "Could not start the monitor", e)
    }
}
