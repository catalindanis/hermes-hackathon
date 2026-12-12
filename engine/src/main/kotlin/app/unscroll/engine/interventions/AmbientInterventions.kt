package app.unscroll.engine.interventions

import app.unscroll.engine.config.FadeConfig
import app.unscroll.engine.config.HapticConfig
import kotlin.math.floor

/** A bar that fills until the stopping point. */
class TimeBar : Intervention {
    override val id = InterventionId.TIME_BAR
    override val shownInObservation = true

    override fun onTick(moment: Moment): Cue {
        val minutes = moment.inputs.sessionMinutes
        val progress = (minutes / moment.stoppingMinute).coerceIn(0.0, 1.0)
        return Cue(mapOf("minutes" to minutes, "progress" to progress))
    }
}

/** A gentle vibration every `haptic.intervalMinutes`. A late tick gets only the latest pulse. */
class HapticPulse(private val config: HapticConfig) : Intervention {
    override val id = InterventionId.HAPTIC_PULSE
    override val shownInObservation = true

    override fun onTick(moment: Moment): Cue? {
        val pulse = floor(moment.inputs.sessionMinutes / config.intervalMinutes).toInt()
        return if (pulse >= 1) Cue(mapOf("pulse" to pulse.toDouble()), onceKey = pulse) else null
    }
}

/** A tint that grows from `fade.startMinutes` to `fade.endMinutes`, up to `fade.maxAlpha` times the level. */
class TintFade(private val config: FadeConfig) : Intervention {
    override val id = InterventionId.TINT_FADE

    override fun onTick(moment: Moment): Cue? {
        val length = (config.endMinutes - config.startMinutes).toDouble()
        val progress = ((moment.inputs.sessionMinutes - config.startMinutes) / length).coerceIn(0.0, 1.0)
        val alpha = config.maxAlpha * progress * moment.level
        return if (alpha > 0.0) Cue(mapOf("alpha" to alpha)) else null
    }
}

/** True grayscale once the fade is complete. */
class SystemGrayscaleAtFadeEnd(private val config: FadeConfig) : Intervention {
    override val id = InterventionId.SYSTEM_GRAYSCALE

    override fun onTick(moment: Moment): Cue? = if (moment.inputs.sessionMinutes >= config.endMinutes) Cue() else null
}
