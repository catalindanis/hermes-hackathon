package app.unscroll.sensing

import app.unscroll.engine.model.AppClosed
import app.unscroll.engine.model.AppEvent
import app.unscroll.engine.model.AppOpened
import java.time.Instant

/**
 * Turns raw usage events into [AppOpened]/[AppClosed] for the target apps only. Live sensing and the history
 * backfill both go through it, so they follow the same rules. The caller picks the time stamped on each event.
 */
class TargetEvents(targets: Set<String>) {
    private val tracker = ForegroundTracker(targets)

    /** The target app that is open now, or null. */
    var openPackage: String? = null
        private set

    /** Changes the target apps. Closes the open one when it is no longer a target. */
    fun setTargets(targets: Set<String>, at: Instant): List<AppEvent> {
        tracker.targets = targets
        return if (openPackage != null && openPackage !in targets) close(at) else emptyList()
    }

    /** One poll's resume events (any order). A new open of a target closes the one before it first. */
    fun onResumes(events: List<ResumeEvent>, at: Instant): List<AppEvent> =
        when (val change = tracker.onEvents(events)) {
            is ForegroundChange.EnteredTarget -> {
                val closed = close(at)
                openPackage = change.event.packageName
                closed + AppOpened(change.event.packageName, at)
            }
            is ForegroundChange.LeftTarget -> close(at)
            null -> emptyList()
        }

    /** Screen off (or the monitor stopping): closes the open target, and the next resume counts as a fresh open. */
    fun onScreenOff(at: Instant): List<AppEvent> {
        tracker.reset()
        return close(at)
    }

    private fun close(at: Instant): List<AppEvent> {
        val pkg = openPackage ?: return emptyList()
        openPackage = null
        return listOf(AppClosed(pkg, at))
    }
}
