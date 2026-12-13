package app.unscroll.ui.onboarding

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.unscroll.sensing.Permissions

/** Connects [OnboardingScreen] to its ViewModel and to the Android permission screens. */
@Composable
fun OnboardingRoute(viewModel: OnboardingViewModel, planWeeks: Int) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshPermissions()
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshPermissions()
        onPauseOrDispose {}
    }
    BackHandler(enabled = uiState.step != OnboardingStep.PROMISE, onBack = viewModel::back)

    OnboardingScreen(
        uiState = uiState,
        planWeeks = planWeeks,
        onNext = viewModel::next,
        onBack = viewModel::back,
        onAllowUsageAccess = { context.openSettings(Permissions.usageAccessSettingsIntent()) },
        onAllowOverlay = { context.openSettings(Permissions.overlaySettingsIntent(context)) },
        onAllowNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val canAsk = !askedForNotifications ||
                    (context as? Activity)?.shouldShowRequestPermissionRationale(
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == true
                if (canAsk) {
                    askedForNotifications = true
                    notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    // After two refusals Android shows no dialog, so open the app's notification settings.
                    context.openSettings(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
            }
        },
        onTargetChange = viewModel::setTargetSelected,
        onHobbyClick = viewModel::chooseHobby,
        onInviteCodeChange = viewModel::onInviteCodeChange,
        onApplyInvite = viewModel::applyInviteCode,
        onDone = viewModel::finish
    )
}

/** Some phones lack a settings screen; a missing one must not crash onboarding. */
private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w("Onboarding", "No settings screen for ${intent.action}", e)
    }
}
