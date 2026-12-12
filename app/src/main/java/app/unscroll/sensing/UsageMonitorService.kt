package app.unscroll.sensing

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.unscroll.BuildConfig
import app.unscroll.R
import app.unscroll.overlay.OverlayManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service (type `specialUse`) that polls `UsageStatsManager.queryEvents` and shows the test overlay
 * while a target app is in front. Polling stops while the screen is off and slows down when no target is open.
 */
class UsageMonitorService : Service() {
    /** Wall-clock time: usage event timestamps are wall-clock, so this must not be the demo clock. */
    var nowMillis: () -> Long = System::currentTimeMillis

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tracker = ForegroundTracker(SensingDefaults.targetPackages)
    private lateinit var overlay: OverlayManager
    private lateinit var usageStats: UsageStatsManager
    private var pollJob: Job? = null

    @Volatile private var screenOn = true
    private var lastQueryEnd = 0L
    private var lastSeenEventMillis = 0L

    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> onScreenOff()
                    Intent.ACTION_SCREEN_ON -> onScreenOn()
                }
            }
        }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        overlay = OverlayManager(this)
        usageStats = getSystemService(UsageStatsManager::class.java)
        screenOn = getSystemService(PowerManager::class.java).isInteractive
        lastQueryEnd = nowMillis() - QUERY_OVERLAP_MS
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startInForeground()
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not start in foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (screenOn) startPolling()
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        overlay.hide()
        super.onDestroy()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.monitor_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val notification =
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.monitor_notification_title))
                .setContentText(getString(R.string.monitor_notification_text))
                .setOngoing(true)
                .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun onScreenOff() {
        screenOn = false
        pollJob?.cancel()
        // Receivers run on the main thread, like every overlay call.
        overlay.hide()
        debugLog("screen off: polling paused")
    }

    private fun onScreenOn() {
        screenOn = true
        debugLog("screen on: polling resumed")
        startPolling()
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        val previous = pollJob
        pollJob =
            scope.launch {
                previous?.cancelAndJoin()
                // The screen was off: the next resume counts as a fresh open.
                tracker.reset()
                while (isActive) {
                    pollOnce()
                    val wait = PollSchedule.nextDelayMs(tracker.inTarget, screenOn) ?: break
                    delay(wait)
                }
            }
    }

    private suspend fun pollOnce() {
        try {
            val now = nowMillis()
            // Re-read a short overlap: events can be written with a timestamp slightly before the last query end.
            val events = queryResumeEvents(lastQueryEnd - QUERY_OVERLAP_MS, now)
                .filter { it.timeMillis > lastSeenEventMillis }
            lastQueryEnd = now
            if (events.isEmpty()) return
            lastSeenEventMillis = events.maxOf { it.timeMillis }
            events.forEach { debugLog("resumed ${it.packageName} latency=${now - it.timeMillis}ms") }
            when (val change = tracker.onEvents(events)) {
                is ForegroundChange.EnteredTarget -> {
                    debugLog("open ${change.event.packageName} detected after ${now - change.event.timeMillis}ms")
                    withContext(Dispatchers.Main) { overlay.show() }
                }
                is ForegroundChange.LeftTarget -> {
                    debugLog("exit detected after ${now - change.event.timeMillis}ms")
                    withContext(Dispatchers.Main) { overlay.hide() }
                }
                null -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            Log.e(TAG, "Poll failed", e)
        }
    }

    private fun queryResumeEvents(from: Long, to: Long): List<ResumeEvent> {
        val resumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }
        val result = mutableListOf<ResumeEvent>()
        val usageEvents = usageStats.queryEvents(from, to) ?: return result
        val event = UsageEvents.Event()
        while (usageEvents.getNextEvent(event)) {
            if (event.eventType == resumed) result += ResumeEvent(event.packageName, event.timeStamp)
        }
        return result
    }

    /** Package names are only logged in debug builds (privacy convention). */
    private fun debugLog(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    companion object {
        private const val TAG = "UsageMonitor"
        private const val CHANNEL_ID = "usage_monitor"
        private const val NOTIFICATION_ID = 1
        private const val QUERY_OVERLAP_MS = 2_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, UsageMonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UsageMonitorService::class.java))
        }
    }
}
