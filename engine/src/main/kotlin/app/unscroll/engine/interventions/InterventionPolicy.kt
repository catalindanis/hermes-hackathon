package app.unscroll.engine.interventions

import app.unscroll.engine.bandit.VariantSelector
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.friction.FrictionModel
import app.unscroll.engine.plan.PlanSchedule
import java.time.Instant

/**
 * Decides what to show in a target app. All time comes from the [SessionContext].
 *
 * A session is identified by [SessionContext.sessionStart]: once-per-session cues and variants are forgotten when
 * it changes. The stopping point only moves earlier within a session, so a danger zone that comes and goes (another
 * app, a new hour) can't move it back. State is kept in memory. Safe to call from several threads.
 */
class InterventionPolicy(
    private val config: AppConfig,
    private val bandit: VariantSelector,
    private val prompts: PromptCatalog
) {
    private val interventions = InterventionRegistry.create(config)

    private var sessionStart: Instant? = null

    /** The earliest stopping point of the session so far. */
    private var stoppingMinute = Int.MAX_VALUE
    private val shownOnce = HashSet<Pair<InterventionId, Int>>()

    /** The variant of each layer (a tick cue without a once key), so it doesn't change between ticks. */
    private val layerVariants = HashMap<InterventionId, String>()

    fun onOpen(ctx: SessionContext): List<InterventionDecision> = decide(ctx) { onOpen(it) }

    /** Called about every second while a target app is in front. */
    fun onTick(ctx: SessionContext): List<InterventionDecision> = decide(ctx, ticking = true) { onTick(it) }

    /** Called when the person closes the card [id] to leave: the open pause or the stopping point. */
    fun onDismissed(id: InterventionId, ctx: SessionContext): List<InterventionDecision> =
        decide(ctx) { onDismissed(id, it) }

    @Synchronized
    private fun decide(
        ctx: SessionContext,
        ticking: Boolean = false,
        cueOf: Intervention.(Moment) -> Cue?
    ): List<InterventionDecision> {
        if (ctx.sessionStart != sessionStart) {
            sessionStart = ctx.sessionStart
            stoppingMinute = Int.MAX_VALUE
            shownOnce.clear()
            layerVariants.clear()
        }

        val observing = PlanSchedule.isObservation(ctx.inputs.planWeek, config.plan)
        val moment = moment(ctx)

        return interventions
            .filter { !observing || it.shownInObservation }
            .mapNotNull { intervention ->
                val cue = intervention.cueOf(moment) ?: return@mapNotNull null
                val id = intervention.id
                if (cue.onceKey != null && !shownOnce.add(id to cue.onceKey)) return@mapNotNull null

                val variant = if (ticking && cue.onceKey == null) {
                    layerVariants.getOrPut(id) { pickVariant(id) }
                } else {
                    pickVariant(id)
                }
                InterventionDecision(id, variant, cue.params)
            }
    }

    private fun moment(ctx: SessionContext): Moment {
        val inputs = ctx.inputs
        val level = FrictionModel.level(inputs, config.friction) *
            PlanSchedule.rampMultiplier(inputs.planWeek, config.plan)
        val early = if (inputs.inDangerZone) config.stoppingPoint.dangerZoneEarlyMinutes else 0
        stoppingMinute = minOf(stoppingMinute, (config.stoppingPoint.minutes - early).coerceAtLeast(1))
        return Moment(inputs, level, stoppingMinute)
    }

    private fun pickVariant(id: InterventionId): String {
        val variants = prompts.variantIds(id)
        return if (variants.isEmpty()) DEFAULT_VARIANT else bandit.pick(id, variants)
    }

    companion object {
        /** The variant id of an intervention without prompts in the catalog. */
        const val DEFAULT_VARIANT = "default"
    }
}
