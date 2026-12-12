package app.unscroll.debug

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.UnscrollApp
import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.sensing.Permissions
import app.unscroll.sensing.UsageMonitorService

/** Debug-only screen: grant permissions, start or stop the monitor (#3) and show each card (#15). */
class DebugActivity : ComponentActivity() {
    private data class PermissionState(val usage: Boolean, val overlay: Boolean, val notifications: Boolean)

    private var state by mutableStateOf(PermissionState(usage = false, overlay = false, notifications = false))

    private var askedForNotifications = false

    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(stringResource(R.string.debug_title), style = MaterialTheme.typography.headlineSmall)
                        PermissionRow(R.string.debug_usage_access, state.usage) {
                            open(Permissions.usageAccessSettingsIntent())
                        }
                        PermissionRow(R.string.debug_overlay, state.overlay) {
                            open(Permissions.overlaySettingsIntent(this@DebugActivity))
                        }
                        PermissionRow(R.string.debug_notifications, state.notifications) { requestNotifications() }
                        Button(
                            onClick = { UsageMonitorService.start(this@DebugActivity) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.debug_start_service)) }
                        OutlinedButton(
                            onClick = { UsageMonitorService.stop(this@DebugActivity) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.debug_stop_service)) }
                        Text(stringResource(R.string.debug_hint), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.debug_cards_title), style = MaterialTheme.typography.titleMedium)
                        CardButton(R.string.debug_card_pause) { showCard(InterventionId.OPEN_PAUSE) }
                        CardButton(R.string.debug_card_wind_down) { showCard(InterventionId.WIND_DOWN) }
                        CardButton(R.string.debug_card_stopping_point) { showCard(InterventionId.STOPPING_POINT) }
                        CardButton(R.string.debug_card_soft_landing) { showCard(InterventionId.SOFT_LANDING) }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (askedForNotifications && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            // Denied twice: the system no longer shows the dialog, so send the user to the app's settings.
            open(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        } else {
            askedForNotifications = true
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Some OEM builds lack a settings screen; a missing one must not crash the debug screen. */
    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("DebugActivity", "No settings screen for ${intent.action}", e)
        }
    }

    /** Shows a card with the first wording of its catalog, as a policy decision (#11) would. */
    private fun showCard(id: InterventionId) {
        val container = (application as UnscrollApp).container
        val variant = container.promptCatalog.variantIds(id).firstOrNull() ?: return
        val target = container.config.targets.defaultPackages.firstOrNull()
        container.cardController.show(InterventionDecision(id, variant, emptyMap()), target)
    }

    private fun refresh() {
        state = PermissionState(
            usage = Permissions.hasUsageAccess(this),
            overlay = Permissions.canDrawOverlays(this),
            notifications = Permissions.hasPostNotifications(this)
        )
    }
}

@Composable
private fun CardButton(label: Int, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
}

@Composable
private fun PermissionRow(label: Int, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (granted) R.string.debug_granted else R.string.debug_missing))
        }
        if (!granted) Button(onClick = onGrant) { Text(stringResource(R.string.debug_grant)) }
    }
}
