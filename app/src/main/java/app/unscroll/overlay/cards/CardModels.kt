package app.unscroll.overlay.cards

import app.unscroll.data.local.model.InterventionRating
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.catalog.Suggestion
import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId

/**
 * What one card shows. [textKey] and [suggestionKey] are string resource names from the catalogs; a soft landing
 * prompt takes the suggestion as `%1$s`.
 */
data class CardUiState(
    val interventionId: InterventionId,
    val variantId: String,
    val textKey: String,
    val suggestionId: String? = null,
    val suggestionKey: String? = null,
    /** Seconds left in the breath pause countdown; 0 when it is over or skipped. */
    val secondsLeft: Int = 0,
    val rating: InterventionRating? = null,
    val finished: Boolean = false
)

/** Reported for every rating and for "I don't need this now", so the bandit can learn (#16). */
data class CardOutcome(val interventionId: InterventionId, val variantId: String, val helped: Boolean)

/**
 * How a card ended, for the window that hosts it. [WENT_HOME] ("I don't need this now") and [DISMISSED] (close, "Not
 * now", the stopping point's OK) are dismissals the policy can answer; [CLOSED] ("Open anyway", "I'll do it") is not.
 */
enum class CardExit { CLOSED, DISMISSED, WENT_HOME }

object CardMapper {
    /** The interventions shown as cards. The ambient ones (tint, time bar, haptics, grayscale) are #14's layers. */
    val cardInterventions: Set<InterventionId> =
        setOf(
            InterventionId.OPEN_PAUSE,
            InterventionId.WIND_DOWN,
            InterventionId.STOPPING_POINT,
            InterventionId.SOFT_LANDING
        )

    /** The breath pause length, in seconds, read from the decision's params. */
    const val PARAM_SECONDS = "seconds"

    /**
     * Builds the card for [decision], or returns null when it is not a card, its variant is not in [prompts], or a
     * soft landing has no [suggestion]. A pause without [PARAM_SECONDS] counts down [defaultPauseSeconds].
     */
    fun toUiState(
        decision: InterventionDecision,
        prompts: PromptCatalog,
        suggestion: Suggestion?,
        defaultPauseSeconds: Int
    ): CardUiState? {
        if (decision.id !in cardInterventions) return null
        val prompt = prompts.prompts.firstOrNull { it.id == decision.variantId && it.intervention == decision.id }
            ?: return null
        val base = CardUiState(decision.id, prompt.id, prompt.textKey)
        return when (decision.id) {
            InterventionId.OPEN_PAUSE -> {
                val seconds = decision.params[PARAM_SECONDS]?.toInt() ?: defaultPauseSeconds
                base.copy(secondsLeft = seconds.coerceAtLeast(0))
            }
            InterventionId.SOFT_LANDING ->
                suggestion?.let { base.copy(suggestionId = it.id, suggestionKey = it.nextKey) }
            else -> base
        }
    }
}
