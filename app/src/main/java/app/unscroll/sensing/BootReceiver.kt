package app.unscroll.sensing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.unscroll.UnscrollApp
import app.unscroll.access.startAfterBoot
import kotlinx.coroutines.launch

/**
 * Starts the monitor again after a reboot or an app update, when usage access is still granted and `AccessGate` allows
 * it.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val container = (context.applicationContext as UnscrollApp).container
        // The gate reads the settings file, so the broadcast is held open while it does.
        val pending = goAsync()
        container.appScope.launch {
            try {
                startAfterBoot(container.accessGate.state, Permissions.hasUsageAccess(context)) {
                    UsageMonitorService.start(context)
                }
            } catch (e: RuntimeException) {
                // For example ForegroundServiceStartNotAllowedException. Never crash on boot.
                Log.w(TAG, "Could not start the monitor: ${e::class.java.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
