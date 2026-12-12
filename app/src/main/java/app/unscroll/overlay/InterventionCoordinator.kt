package app.unscroll.overlay

import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.interventions.InterventionPolicy
import app.unscroll.engine.interventions.SessionContext
import app.unscroll.engine.time.Clock
import app.unscroll.overlay.cards.CardMapper
import app.unscroll.overlay.cards.CardRecorder
import app.unscroll.sensing.SensingEvent
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where the coordinator puts decisions. Main thread only. */
interface InterventionSurface {
    /**
     * One tick's ambient decisions: a layer stays on only while it is in the list. Returns the ids that reached the
     * screen (no overlay permission or no grayscale permission leaves some out).
     */
    fun renderAmbient(decisions: List<InterventionDecision>): Set<InterventionId>

    fun clearAmbient()

    fun showCard(decision: InterventionDecision, openId: Long?): Boolean

    fun hideCardsExcept(keep: Set<InterventionId>)
}

/** The overlay windows of `AppContainer`. */
class AndroidInterventionSurface(private val overlay: OverlayManager, private val cards: CardController) :
    InterventionSurface {
    override fun renderAmbient(decisions: List<InterventionDecision>): Set<InterventionId> {
        overlay.render(decisions)
        return decisions.map { it.id }.filterTo(HashSet()) { id ->
            when (id) {
                InterventionId.HAPTIC_PULSE -> true
                InterventionId.SYSTEM_GRAYSCALE -> overlay.canUseGrayscale
                else -> overlay.isShowing
            }
        }
    }

    override fun clearAmbient() = overlay.clear()

    override fun showCard(decision: InterventionDecision, openId: Long?) = cards.show(decision, openId)

    override fun hideCardsExcept(keep: Set<InterventionId>) = cards.hideAllExcept(keep)
}

/**
 * The thin glue between sensing and the overlay: each [SensingEvent] goes through the [policy], and its decisions go
 * to the [surface] (ambient layers every tick, cards when they come). Logic stays in the engine. Also logs every shown
 * ambient cue as an `InterventionShow` (cards log their own): a layer once per session, each haptic pulse. Writes run
 * in [scope]. Call from the main thread.
 */
class InterventionCoordinator(
    private val policy: InterventionPolicy,
    private val surface: InterventionSurface,
    private val recorder: CardRecorder,
    private val clock: Clock,
    private val scope: CoroutineScope
) {
    /** The latest context, kept after the app closes: a dismissal arrives as the person leaves. */
    private var context: SessionContext? = null
    private var openId: Long? = null
    private var loggedSession: Instant? = null
    private val loggedLayers = HashSet<InterventionId>()

    fun onEvent(event: SensingEvent) {
        when (event) {
            is SensingEvent.Opened -> {
                // A card left from before (a soft landing) makes way for the new open.
                surface.hideCardsExcept(emptySet())
                context = event.context
                openId = event.openId
                route(policy.onOpen(event.context), ticking = false)
            }
            is SensingEvent.Tick -> {
                context = event.context
                route(policy.onTick(event.context), ticking = true)
            }
            is SensingEvent.Closed -> {
                surface.clearAmbient()
                // The soft landing is shown as the person leaves, so it stays.
                surface.hideCardsExcept(setOf(InterventionId.SOFT_LANDING))
            }
        }
    }

    /** The card [id] was dismissed: shows what the policy answers (a soft landing). */
    fun onDismissed(id: InterventionId) {
        val ctx = context ?: return
        route(policy.onDismissed(id, ctx), ticking = false)
    }

    private fun route(decisions: List<InterventionDecision>, ticking: Boolean) {
        val (cards, ambient) = decisions.partition { it.id in CardMapper.cardInterventions }
        if (ticking) {
            val shown = surface.renderAmbient(ambient)
            logAmbient(ambient.filter { it.id in shown })
        }
        cards.forEach { surface.showCard(it, openId) }
    }

    private fun logAmbient(decisions: List<InterventionDecision>) {
        val session = context?.sessionStart
        if (session != loggedSession) {
            loggedSession = session
            loggedLayers.clear()
        }
        val at = clock.now()
        decisions
            .filter { it.id == InterventionId.HAPTIC_PULSE || loggedLayers.add(it.id) }
            .forEach { scope.launch { recorder.shown(it.id, it.variantId, at) } }
    }
}
