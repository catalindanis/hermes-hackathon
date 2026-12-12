package app.unscroll.sensing

/** A usage event reduced to what sensing needs. Free of Android types so it can be unit-tested on the JVM. */
data class ResumeEvent(val packageName: String, val timeMillis: Long)

sealed interface ForegroundChange {
    val event: ResumeEvent

    data class EnteredTarget(override val event: ResumeEvent) : ForegroundChange

    data class LeftTarget(override val event: ResumeEvent) : ForegroundChange
}

/** Tracks which app is in front from `ACTIVITY_RESUMED` events and reports target enter/leave transitions. */
class ForegroundTracker(private val targets: Set<String>) {
    var foregroundPackage: String? = null
        private set

    val inTarget: Boolean get() = foregroundPackage in targets

    /** Applies one poll's events (any order) and returns the net change, or null when nothing relevant changed. */
    fun onEvents(events: List<ResumeEvent>): ForegroundChange? {
        val latest = events.maxByOrNull { it.timeMillis } ?: return null
        val wasTarget = inTarget
        foregroundPackage = latest.packageName
        return when {
            !wasTarget && inTarget -> ForegroundChange.EnteredTarget(latest)
            wasTarget && !inTarget -> ForegroundChange.LeftTarget(latest)
            wasTarget && inTarget && events.any { it.packageName !in targets } ->
                // Switched from one target through another app to a target within one poll: treat as a new open.
                ForegroundChange.EnteredTarget(latest)
            else -> null
        }
    }

    /** Forgets the foreground app (e.g. screen off), so the next resume counts as a fresh open. */
    fun reset() {
        foregroundPackage = null
    }
}

/** How long to wait before the next poll; null means don't poll (screen off). */
object PollSchedule {
    fun nextDelayMs(
        inTarget: Boolean,
        screenOn: Boolean,
        activeMs: Long = SensingDefaults.POLL_ACTIVE_MS,
        idleMs: Long = SensingDefaults.POLL_IDLE_MS
    ): Long? = when {
        !screenOn -> null
        inTarget -> activeMs
        else -> idleMs
    }
}
