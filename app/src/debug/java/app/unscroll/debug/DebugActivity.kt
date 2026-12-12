package app.unscroll.debug

import android.Manifest
import android.os.Build
import android.os.Bundle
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
import app.unscroll.sensing.Permissions
import app.unscroll.sensing.UsageMonitorService

/** Debug-only screen for the sensing spike (#3): grant permissions and start or stop the monitor. */
class DebugActivity : ComponentActivity() {
    private data class PermissionState(val usage: Boolean, val overlay: Boolean, val notifications: Boolean)

    private var state by mutableStateOf(PermissionState(usage = false, overlay = false, notifications = false))

    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(stringResource(R.string.debug_title), style = MaterialTheme.typography.headlineSmall)
                        PermissionRow(R.string.debug_usage_access, state.usage) {
                            startActivity(Permissions.usageAccessSettingsIntent())
                        }
                        PermissionRow(R.string.debug_overlay, state.overlay) {
                            startActivity(Permissions.overlaySettingsIntent(this@DebugActivity))
                        }
                        PermissionRow(R.string.debug_notifications, state.notifications) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        Button(
                            onClick = { UsageMonitorService.start(this@DebugActivity) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.debug_start_service)) }
                        OutlinedButton(
                            onClick = { UsageMonitorService.stop(this@DebugActivity) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.debug_stop_service)) }
                        Text(stringResource(R.string.debug_hint), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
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
private fun PermissionRow(label: Int, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (granted) R.string.debug_granted else R.string.debug_missing))
        }
        if (!granted) Button(onClick = onGrant) { Text(stringResource(R.string.debug_grant)) }
    }
}
