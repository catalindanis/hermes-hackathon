package app.unscroll.sensing

/** A usage event reduced to what sensing needs. Free of Android types so it can be unit-tested on the JVM. */
sealed interface RawUsageEvent {
    /** Wall-clock time from `UsageStatsManager`. */
    val timeMillis: Long
}

/** An activity of [packageName] came to the front. */
data class ResumeEvent(val packageName: String, override val timeMillis: Long) : RawUsageEvent

/** The screen stopped being interactive. */
data class ScreenOffEvent(override val timeMillis: Long) : RawUsageEvent

sealed interface ForegroundChange {
    val event: ResumeEvent

    data class EnteredTarget(override val event: ResumeEvent) : ForegroundChange

    data class LeftTarget(override val event: ResumeEvent) : ForegroundChange
}

/** Tracks which app is in front from `ACTIVITY_RESUMED` events and reports target enter/leave transitions. */
class ForegroundTracker(var targets: Set<String>) {
    var foregroundPackage: String? = null
        private set

    val inTarget: Boolean get() = foregroundPackage in targets

    /** Applies one poll's events (any order) and returns the net change, or null when nothing relevant changed. */
    fun onEvents(events: List<ResumeEvent>): ForegroundChange? {
        val latest = events.maxByOrNull { it.timeMillis } ?: return null
        val wasTarget = inTarget
        val previous = foregroundPackage
        foregroundPackage = latest.packageName
        return when {
            !wasTarget && inTarget -> ForegroundChange.EnteredTarget(latest)
            wasTarget && !inTarget -> ForegroundChange.LeftTarget(latest)
            wasTarget && inTarget && (previous != latest.packageName || events.any { it.packageName !in targets }) ->
                // Another target, or the same one again through another app within one poll: a new open.
                ForegroundChange.EnteredTarget(latest)
            else -> null
        }
    }

    /** Forgets the foreground app (e.g. screen off), so the next resume counts as a fresh open. */
    fun reset() {
        foregroundPackage = null
    }
}

/**
 * Chooses each poll's query range and drops events already seen. Each query re-reads [overlapMs] before the last
 * query end, because the system can write an event with a timestamp slightly before a query that already ran.
 */
class EventWindow(private val overlapMs: Long) {
    private var lastQueryEnd: Long? = null
    private var lastSeenMillis = Long.MIN_VALUE

    /** The `[from, to)` range to query now. After a pause (screen off) it covers the whole gap. */
    fun range(now: Long): LongRange = ((lastQueryEnd ?: now) - overlapMs) until now

    /** Records that the range ending at [now] was queried and returns only events not returned before. */
    fun accept(events: List<ResumeEvent>, now: Long): List<ResumeEvent> {
        lastQueryEnd = now
        val fresh = events.filter { it.timeMillis > lastSeenMillis }
        fresh.maxOfOrNull { it.timeMillis }?.let { lastSeenMillis = it }
        return fresh
    }
}

/** How long to wait before the next poll; null means don't poll (screen off). */
object PollSchedule {
    fun nextDelayMs(inTarget: Boolean, screenOn: Boolean, activeMs: Long, idleMs: Long): Long? = when {
        !screenOn -> null
        inTarget -> activeMs
        else -> idleMs
    }
}
