package app.unscroll.sensing

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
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
import app.unscroll.UnscrollApp
import app.unscroll.access.runUntilLocked
import app.unscroll.overlay.OverlayManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service (type `specialUse`) that polls `UsageStatsManager.queryEvents` and feeds [UsageMonitor], which
 * records opens and sessions and publishes `SensingEvent`s, which `InterventionCoordinator` turns into policy
 * decisions on screen. Polling stops while the screen is off and slows down when no target is open. It also runs the
 * `FriendsListener` for friend notifications. All of it happens only while `AccessGate` allows it: when the gate locks,
 * the overlay is cleared and the service stops (ADR 0007). Every failure is caught and logged: the service never
 * crashes.
 */
class UsageMonitorService : Service() {
    private val container by lazy { (application as UnscrollApp).container }
    private val monitor by lazy { container.usageMonitor }
    private val config by lazy { container.config }

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> logError("Monitor job failed", e) }
    )

    private lateinit var overlay: OverlayManager

    /** Completes once the monitor has started. A locked gate leaves it open, so nothing is polled. */
    private val started = CompletableDeferred<Unit>()
    private var pollJob: Job? = null
    private var gateJob: Job? = null

    @Volatile private var screenOn = true
    private val window by lazy { EventWindow(config.poll.queryOverlapMs.toLong()) }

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
        overlay = container.overlay
        screenOn = runCatching { getSystemService(PowerManager::class.java).isInteractive }.getOrDefault(true)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun watchGate() {
        if (gateJob != null) return
        gateJob = scope.launch {
            guarded("Access gate failed") {
                runUntilLocked(
                    container.accessGate.state,
                    run = ::startMonitoring,
                    lock = { withContext(Dispatchers.Main) { lockDown() } }
                )
            }
        }
    }

    private fun startMonitoring() {
        scope.launch {
            // Before the first pick, so the bandit continues where it was.
            guarded("Bandit restore failed") { container.banditStore.restore() }
            // Subscribed before start, which can already report a target app in front.
            val subscribed = CompletableDeferred<Unit>()
            scope.launch(Dispatchers.Main) {
                try {
                    val coordinator = container.interventionCoordinator
                    monitor.events
                        .onSubscription { subscribed.complete(Unit) }
                        .collect { event -> guarded("Intervention failed") { coordinator.onEvent(event) } }
                } finally {
                    subscribed.complete(Unit)
                }
            }
            subscribed.await()
            // The paywall's demo controls open the gate before the sample history is written.
            guarded("Demo wait failed") { container.demoController.awaitIdle() }
            guarded("Start failed") { monitor.start() }
            started.complete(Unit)
        }
        scope.launch {
            started.await()
            container.settingsStore.settings.collect { guarded("Settings update failed") { monitor.onSettings(it) } }
        }
        // Friend notifications (ADR 0003: Realtime in this service, no FCM). It retries by itself and never throws.
        scope.launch { guarded("Friends listener failed") { container.friendsListener.run() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startInForeground()
        } catch (e: RuntimeException) {
            logError("Could not start in foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }
        watchGate()
        if (screenOn) startPolling()
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        // The app scope outlives the service, so the open session is still saved.
        container.appScope.launch { guarded("Close on stop failed") { monitor.onScreenOff() } }
        runCatching { overlay.clear() }
        runCatching { container.cardController.hideAll() }
        super.onDestroy()
    }

    /** The free days are used up and there is no Plus: nothing stays on screen. */
    private fun lockDown() {
        pollJob?.cancel()
        runCatching { overlay.clear() }
        runCatching { container.cardController.hideAll() }
        stopSelf()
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
                .setColor(getColor(R.color.brand_orange))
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
        scope.launch { guarded("Screen off failed") { monitor.onScreenOff() } }
        // Receivers run on the main thread, like every overlay call. Restores the display colours too.
        runCatching { overlay.clear() }
        debugLog("screen off: polling paused")
    }

    private fun onScreenOn() {
        screenOn = true
        debugLog("screen on: polling resumed")
        startPolling()
        // The access token may have expired while the phone slept; friend notifications need a valid one.
        scope.launch { guarded("Session refresh failed") { container.authRepository.ensureSignedIn() } }
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        val previous = pollJob
        pollJob =
            scope.launch {
                previous?.cancelAndJoin()
                started.await()
                while (isActive) {
                    guarded("Poll failed") { pollOnce() }
                    val wait = PollSchedule.nextDelayMs(
                        inTarget = monitor.inTarget,
                        screenOn = screenOn,
                        activeMs = config.poll.activeMs.toLong(),
                        idleMs = config.poll.idleMs.toLong()
                    ) ?: break
                    delay(wait)
                }
            }
    }

    private suspend fun pollOnce() {
        // Usage event timestamps are wall-clock, so the query range is too (not the demo clock).
        val now = container.wallClock.now().toEpochMilli()
        val range = window.range(now)
        // queryEvents is a blocking binder call.
        val queried = withContext(Dispatchers.IO) {
            container.usageEventSource.query(range.first, now).filterIsInstance<ResumeEvent>()
        }
        val events = window.accept(queried, now)
        events.forEach { debugLog("resumed ${it.packageName} latency=${now - it.timeMillis}ms") }
        if (events.isNotEmpty()) monitor.onResumes(events)
        monitor.tick()
    }

    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError(what, e)
        }
    }

    /** Package names are only logged in debug builds (privacy convention). */
    private fun debugLog(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    companion object {
        private const val TAG = "UsageMonitor"
        private const val CHANNEL_ID = "usage_monitor"
        private const val NOTIFICATION_ID = 1

        /** Release builds log only the exception type: a message could hold a package name. */
        private fun logError(what: String, e: Throwable) {
            if (BuildConfig.DEBUG) Log.e(TAG, what, e) else Log.e(TAG, "$what: ${e::class.java.simpleName}")
        }

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, UsageMonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UsageMonitorService::class.java))
        }
    }
}
