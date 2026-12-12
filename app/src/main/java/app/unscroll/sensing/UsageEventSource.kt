package app.unscroll.sensing

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build

/** Reads raw usage events. An interface so the importer can be tested without Android. */
fun interface UsageEventSource {
    /** Resume and screen-off events in the wall-clock range `[from, to)`. A blocking call: run it off the main thread. */
    fun query(from: Long, to: Long): List<RawUsageEvent>
}

/** [UsageEventSource] backed by `UsageStatsManager.queryEvents`. Needs usage access; without it the list is empty. */
class AndroidUsageEventSource(context: Context) : UsageEventSource {
    private val usageStats = context.getSystemService(UsageStatsManager::class.java)

    override fun query(from: Long, to: Long): List<RawUsageEvent> {
        val resumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }
        // Screen events exist from Android 9. Before that, history sessions end when another app resumes.
        val screenOff = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            UsageEvents.Event.SCREEN_NON_INTERACTIVE
        } else {
            null
        }
        val result = mutableListOf<RawUsageEvent>()
        val usageEvents = usageStats.queryEvents(from, to) ?: return result
        val event = UsageEvents.Event()
        while (usageEvents.getNextEvent(event)) {
            when (event.eventType) {
                resumed -> result += ResumeEvent(event.packageName, event.timeStamp)
                screenOff -> result += ScreenOffEvent(event.timeStamp)
            }
        }
        return result
    }
}
