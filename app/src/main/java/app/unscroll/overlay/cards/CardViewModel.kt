package app.unscroll.overlay.cards

import app.unscroll.data.local.model.InterventionRating
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State and actions of one card. A plain class rather than an androidx `ViewModel`: cards live in overlay windows
 * owned by a service, which has no `ViewModelStoreOwner`. [scope] must outlive the card so writes still finish after
 * it closes. The first action that ends the card wins; later ones are ignored.
 *
 * @param pkg the target app the breath pause was shown for; needed to record its open outcome.
 */
class CardViewModel(
    initial: CardUiState,
    private val pkg: String?,
    private val recorder: CardRecorder,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val onOutcome: (CardOutcome) -> Unit,
    private val onExit: (CardExit) -> Unit
) {
    private val state = MutableStateFlow(initial)
    val uiState: StateFlow<CardUiState> = state.asStateFlow()

    private var showId: Deferred<Long>? = null
    private var countdown: Job? = null

    /** Call once the card is on screen: records the show and starts the countdown. */
    fun start() {
        if (showId != null) return
        val initial = state.value
        val at = clock.now()
        showId = scope.async { recorder.shown(initial.interventionId, initial.variantId, at) }
        if (initial.secondsLeft > 0) {
            countdown = scope.launch {
                while (state.value.secondsLeft > 0) {
                    delay(TICK_MS)
                    state.update { it.copy(secondsLeft = (it.secondsLeft - 1).coerceAtLeast(0)) }
                }
            }
        }
    }

    fun skipCountdown() {
        countdown?.cancel()
        state.update { it.copy(secondsLeft = 0) }
    }

    /** Tapping the selected rating again clears it. */
    fun rate(rating: InterventionRating) {
        val show = showId ?: return
        if (state.value.finished) return
        val next = if (state.value.rating == rating) null else rating
        state.update { it.copy(rating = next) }
        scope.launch { recorder.rated(show.await(), next) }
        if (next != null) report(helped = next == InterventionRating.HELPED)
    }

    /** "I don't need this now" on the breath pause. */
    fun dontNeedThis() {
        if (!finish()) return
        recordOpen(OpenOutcome.DISMISSED)
        report(helped = true)
        onExit(CardExit.WENT_HOME)
    }

    /** "Open anyway" on the breath pause. */
    fun openAnyway() {
        if (!finish()) return
        recordOpen(OpenOutcome.INTENTIONAL)
        onExit(CardExit.CLOSED)
    }

    /** "I'll do it" on the soft landing. */
    fun acceptSuggestion() {
        if (!finish()) return
        val suggestionId = state.value.suggestionId
        if (suggestionId != null) {
            val at = clock.now()
            scope.launch { recorder.suggestionDone(suggestionId, at) }
        }
        onExit(CardExit.CLOSED)
    }

    fun close() {
        if (!finish()) return
        onExit(CardExit.CLOSED)
    }

    private fun finish(): Boolean {
        if (state.value.finished) return false
        countdown?.cancel()
        state.update { it.copy(finished = true) }
        return true
    }

    private fun recordOpen(outcome: OpenOutcome) {
        val target = pkg ?: return
        if (state.value.interventionId != InterventionId.OPEN_PAUSE) return
        val at = clock.now()
        scope.launch { recorder.openOutcome(target, at, outcome) }
    }

    private fun report(helped: Boolean) {
        val current = state.value
        onOutcome(CardOutcome(current.interventionId, current.variantId, helped))
    }

    private companion object {
        const val TICK_MS = 1_000L
    }
}
