package app.unscroll.engine.friction

import app.unscroll.engine.config.SessionConfig
import app.unscroll.engine.model.AppClosed
import app.unscroll.engine.model.AppEvent
import app.unscroll.engine.model.AppOpened
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Turns open and close events of target apps (the caller passes no others) into sessions. A break shorter than
 * `session.gapSeconds` does not end a session, and counts toward its length.
 *
 * Sessions are recorded per app, while the friction timer ([sessionMinutes]) keeps running across target apps,
 * so switching between them does not reset it. State is kept in memory.
 */
class SessionTracker(config: SessionConfig, private val clock: Clock) {
    private val gap = Duration.ofSeconds(config.gapSeconds.toLong())
    private val closedSessions = mutableMapOf<String, Session>()
    private var openSession: Session? = null
    private var timerStart: Instant? = null
    private var lastClosedAt: Instant? = null

    /** When the friction timer started, or null when there is no current session. */
    val currentStart: Instant?
        get() = timerStart.takeIf { openSession != null || lastClosedAt.isWithinGapOf(clock.now()) }

    /** Length of the current session across target apps. While none is in front, it stops at the last close. */
    fun sessionMinutes(): Double {
        val start = currentStart ?: return 0.0
        val end = if (openSession != null) clock.now() else lastClosedAt ?: return 0.0
        return Duration.between(start, end).toMillis().coerceAtLeast(0) / MILLIS_PER_MINUTE
    }

    /**
     * Returns the sessions this event changed, to be saved by `pkg` and `start`: a resumed session keeps its start.
     * A repeated open and a close without an open change nothing. An open while another app is still open closes it.
     */
    fun onEvent(event: AppEvent): List<Session> = when (event) {
        is AppOpened -> open(event)
        is AppClosed -> listOfNotNull(openSession?.takeIf { it.pkg == event.pkg }?.let { close(it, event.at) })
    }

    private fun open(event: AppOpened): List<Session> {
        val previous = openSession
        if (previous?.pkg == event.pkg) return emptyList()

        val switchedFrom = previous?.let { close(it, event.at) }
        if (switchedFrom == null && !lastClosedAt.isWithinGapOf(event.at)) timerStart = event.at

        val resumed = closedSessions[event.pkg]?.takeIf { it.end.isWithinGapOf(event.at) }
        val session = resumed?.copy(end = null) ?: Session(event.pkg, start = event.at, end = null)
        openSession = session
        return listOfNotNull(switchedFrom, session)
    }

    private fun close(session: Session, at: Instant): Session {
        val closed = session.copy(end = at)
        closedSessions[closed.pkg] = closed
        lastClosedAt = at
        openSession = null
        return closed
    }

    private fun Instant?.isWithinGapOf(later: Instant) = this != null && Duration.between(this, later) < gap

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000.0
    }
}
