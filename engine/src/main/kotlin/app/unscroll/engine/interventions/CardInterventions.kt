package app.unscroll.engine.interventions

import app.unscroll.engine.config.OpenPauseConfig
import app.unscroll.engine.config.WindDownConfig
import kotlin.math.floor
import kotlin.math.roundToInt

/** A short pause on every open, longer at a higher level. */
class OpenPause(private val config: OpenPauseConfig) : Intervention {
    override val id = InterventionId.OPEN_PAUSE

    override fun onOpen(moment: Moment): Cue {
        val seconds = config.minSeconds + (config.maxSeconds - config.minSeconds) * moment.level
        return Cue(mapOf("seconds" to seconds.roundToInt().toDouble()))
    }
}

/** A heads-up `windDown.leadMinutes` before the stopping point. Skipped once that point has passed. */
class WindDown(private val config: WindDownConfig) : Intervention {
    override val id = InterventionId.WIND_DOWN

    override fun onTick(moment: Moment): Cue? {
        val minutes = moment.inputs.sessionMinutes
        val from = moment.stoppingMinute - config.leadMinutes
        if (minutes < from || minutes >= moment.stoppingMinute) return null
        return Cue(mapOf("minutesLeft" to moment.stoppingMinute - minutes), onceKey = 0)
    }
}

class StoppingPoint : Intervention {
    override val id = InterventionId.STOPPING_POINT

    override fun onTick(moment: Moment): Cue? {
        val minutes = moment.inputs.sessionMinutes
        if (minutes < moment.stoppingMinute) return null
        return Cue(mapOf("minutes" to floor(minutes)), onceKey = 0)
    }
}

/** What to do next: after every dismissed open pause, and once per session after the stopping point. */
class SoftLanding : Intervention {
    override val id = InterventionId.SOFT_LANDING

    override fun onDismissed(dismissed: InterventionId, moment: Moment): Cue? = when (dismissed) {
        InterventionId.OPEN_PAUSE -> Cue()
        InterventionId.STOPPING_POINT -> Cue(onceKey = 0)
        else -> null
    }
}
