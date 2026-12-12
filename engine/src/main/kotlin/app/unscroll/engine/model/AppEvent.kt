package app.unscroll.engine.model

import java.time.Instant

/** A target app coming to the foreground or leaving it. */
sealed interface AppEvent {
    val pkg: String
    val at: Instant
}

data class AppOpened(override val pkg: String, override val at: Instant) : AppEvent

data class AppClosed(override val pkg: String, override val at: Instant) : AppEvent
