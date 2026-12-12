package app.unscroll.sensing

import app.unscroll.engine.interventions.SessionContext
import java.time.Instant

/** What sensing tells the intervention side (#16). Times come from the injected Clock. */
sealed interface SensingEvent {
    /** A target app came to the front. [openId] is the saved `OpenEvent`, so its outcome can be set later. */
    data class Opened(val context: SessionContext, val openId: Long) : SensingEvent

    /** About every `poll.activeMs` while a target app stays in front. */
    data class Tick(val context: SessionContext) : SensingEvent

    /** The target app left the front, or the screen turned off. */
    data class Closed(val pkg: String, val at: Instant) : SensingEvent
}
