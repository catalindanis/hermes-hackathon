package app.unscroll.sensing

import app.unscroll.engine.config.SessionConfig
import app.unscroll.engine.friction.SessionTracker
import app.unscroll.engine.model.AppEvent
import app.unscroll.engine.model.AppOpened
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.Clock
import java.time.Instant
import java.time.ZoneOffset

data class ReplayResult(val opens: List<OpenEvent>, val sessions: List<Session>)

/** Rebuilds opens and sessions from past usage events, with the same rules as live sensing. */
object HistoryReplay {
    /**
     * Replays [events] (any order) for [targets], stamping each open and session with the event's own time.
     * A session still open after the last event ends at [endMillis]. Past opens have no outcome: IGNORED.
     */
    fun replay(
        events: List<RawUsageEvent>,
        targets: Set<String>,
        config: SessionConfig,
        endMillis: Long
    ): ReplayResult {
        val targetEvents = TargetEvents(targets)
        // The tracker reads its clock only for the live friction timer, not in onEvent.
        val sessions = SessionTracker(config, EventClock)
        val saved = LinkedHashMap<Pair<String, Instant>, Session>()
        val opens = mutableListOf<OpenEvent>()

        fun apply(appEvents: List<AppEvent>) = appEvents.forEach { appEvent ->
            if (appEvent is AppOpened) opens += OpenEvent(appEvent.pkg, appEvent.at, OpenOutcome.IGNORED)
            sessions.onEvent(appEvent).forEach { saved[it.pkg to it.start] = it }
        }

        events.sortedBy { it.timeMillis }.forEach { event ->
            val at = Instant.ofEpochMilli(event.timeMillis)
            when (event) {
                is ResumeEvent -> apply(targetEvents.onResumes(listOf(event), at))
                is ScreenOffEvent -> apply(targetEvents.onScreenOff(at))
            }
        }
        apply(targetEvents.onScreenOff(Instant.ofEpochMilli(endMillis)))
        return ReplayResult(opens, saved.values.toList())
    }

    /**
     * When [pkg] stopped being in front after [startMillis]: the first later screen off or resume of another app.
     * Null when the events show none.
     */
    fun firstExitAfter(events: List<RawUsageEvent>, pkg: String, startMillis: Long): Long? = events
        .filter { it.timeMillis > startMillis }
        .sortedBy { it.timeMillis }
        .firstOrNull { it is ScreenOffEvent || (it is ResumeEvent && it.packageName != pkg) }
        ?.timeMillis

    private object EventClock : Clock {
        override fun now(): Instant = Instant.EPOCH

        override val zone = ZoneOffset.UTC
    }
}
