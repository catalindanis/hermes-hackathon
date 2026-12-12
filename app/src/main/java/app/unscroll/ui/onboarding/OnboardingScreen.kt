package app.unscroll.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.R

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    onNext: () -> Unit,
    onAllowUsageAccess: () -> Unit,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onTargetChange: (String, Boolean) -> Unit,
    onHobbyClick: (Hobby) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier.fillMaxSize()) {
        // Keyed, so that each step starts scrolled to the top.
        key(uiState.step) {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
            ) {
                when (uiState.step) {
                    OnboardingStep.PROMISE -> PromiseStep(onNext)
                    OnboardingStep.PERMISSIONS -> PermissionsStep(
                        uiState.permissions,
                        onAllowUsageAccess,
                        onAllowOverlay,
                        onAllowNotifications,
                        onNext
                    )
                    OnboardingStep.DEFAULTS -> DefaultsStep(uiState, onTargetChange, onHobbyClick, onDone)
                }
            }
        }
    }
}

@Composable
private fun PromiseStep(onNext: () -> Unit) {
    Text(
        text = stringResource(R.string.onboarding_promise),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center
    )
    MainButton(R.string.onboarding_start, onNext)
}

@Composable
private fun PermissionsStep(
    permissions: PermissionState,
    onAllowUsageAccess: () -> Unit,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onNext: () -> Unit
) {
    Title(R.string.onboarding_permissions_title)
    PermissionCard(
        title = R.string.onboarding_usage_title,
        explanation = R.string.onboarding_usage_body,
        action = R.string.onboarding_usage_allow,
        granted = permissions.usageAccess,
        onAllow = onAllowUsageAccess
    )
    PermissionCard(
        title = R.string.onboarding_overlay_title,
        explanation = R.string.onboarding_overlay_body,
        action = R.string.onboarding_overlay_allow,
        granted = permissions.overlay,
        onAllow = onAllowOverlay
    )
    PermissionCard(
        title = R.string.onboarding_notifications_title,
        explanation = R.string.onboarding_notifications_body,
        action = R.string.onboarding_notifications_allow,
        granted = permissions.notifications,
        onAllow = onAllowNotifications
    )
    if (!permissions.usageAccess) {
        Text(stringResource(R.string.onboarding_usage_missing), style = MaterialTheme.typography.bodyMedium)
    }
    MainButton(if (permissions.allGranted) R.string.onboarding_continue else R.string.onboarding_skip, onNext)
}

@Composable
private fun PermissionCard(
    @StringRes title: Int,
    @StringRes explanation: Int,
    @StringRes action: Int,
    granted: Boolean,
    onAllow: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(explanation), style = MaterialTheme.typography.bodyMedium)
            if (granted) {
                Text(stringResource(R.string.onboarding_allowed), style = MaterialTheme.typography.labelLarge)
            } else {
                OutlinedButton(onClick = onAllow) { Text(stringResource(action)) }
            }
        }
    }
}

@Composable
private fun DefaultsStep(
    uiState: OnboardingUiState,
    onTargetChange: (String, Boolean) -> Unit,
    onHobbyClick: (Hobby) -> Unit,
    onDone: () -> Unit
) {
    Title(R.string.onboarding_apps_title)
    Column {
        uiState.targets.forEach { target ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = target.selected, role = Role.Checkbox) {
                        onTargetChange(target.packageName, it)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Checkbox(checked = target.selected, onCheckedChange = null)
                Text(appName(target.packageName), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }

    Title(R.string.onboarding_hobby_title)
    Text(stringResource(R.string.onboarding_hobby_body), style = MaterialTheme.typography.bodyMedium)
    Column(Modifier.selectableGroup()) {
        Hobby.entries.forEach { hobby ->
            val selected = uiState.hobby == hobby
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.RadioButton) { onHobbyClick(hobby) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(stringResource(hobby.label), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }

    if (uiState.saveFailed) {
        Text(stringResource(R.string.onboarding_save_failed), style = MaterialTheme.typography.bodyMedium)
    }
    MainButton(R.string.onboarding_done, onDone, enabled = !uiState.isSaving)
}

@Composable
private fun Title(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun MainButton(@StringRes label: Int, onClick: () -> Unit, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}

/** A readable name for the default apps. Other packages are shown as they are. */
@Composable
internal fun appName(packageName: String): String = when (packageName) {
    "com.instagram.android" -> stringResource(R.string.app_instagram)
    "com.zhiliaoapp.musically" -> stringResource(R.string.app_tiktok)
    else -> packageName
}
