package app.unscroll.engine.interventions

import app.unscroll.engine.friction.FrictionInputs

/** What an intervention can look at. */
data class Moment(
    val inputs: FrictionInputs,
    /** `FrictionModel.level × rampMultiplier`, 0.0 to 1.0. */
    val level: Double,
    /** Session minute of the stopping point, already moved earlier in a danger zone. */
    val stoppingMinute: Int
)

/**
 * Something to show now.
 *
 * @property onceKey null for a layer that stays on while it is returned. Otherwise the cue is shown once per
 * session for each key.
 */
data class Cue(val params: Map<String, Double> = emptyMap(), val onceKey: Int? = null)

/** One kind of intervention. Register new ones in [InterventionRegistry]. */
interface Intervention {
    val id: InterventionId

    /** Also shown in the observation week, when nothing adds friction yet. */
    val shownInObservation: Boolean get() = false

    /** The cue when a target app is opened, or null for none. */
    fun onOpen(moment: Moment): Cue? = null

    /** The cue on a tick while a target app is in front, or null for none. */
    fun onTick(moment: Moment): Cue? = null

    /** The cue after the card [dismissed] was closed, or null for none. */
    fun onDismissed(dismissed: InterventionId, moment: Moment): Cue? = null
}
