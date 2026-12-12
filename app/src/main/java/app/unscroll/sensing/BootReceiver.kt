package app.unscroll.sensing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Starts the monitor again after a reboot or an app update, when usage access is still granted. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Permissions.hasUsageAccess(context)) return
        try {
            UsageMonitorService.start(context)
        } catch (e: RuntimeException) {
            // For example ForegroundServiceStartNotAllowedException. Never crash on boot.
            Log.w(TAG, "Could not start the monitor: ${e::class.java.simpleName}")
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
