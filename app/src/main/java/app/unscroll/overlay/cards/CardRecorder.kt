package app.unscroll.overlay.cards

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.model.InterventionRating
import app.unscroll.data.local.model.InterventionShow
import app.unscroll.data.local.model.SuggestionDone
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import java.time.Instant

/** Where cards write what happened. Everything stays on the device. */
interface CardRecorder {
    /** Returns the id of the new `InterventionShow`. */
    suspend fun shown(interventionId: InterventionId, variantId: String, at: Instant): Long

    suspend fun rated(showId: Long, rating: InterventionRating?)

    /** The person closed the card or chose "I don't need this now". */
    suspend fun dismissed(showId: Long)

    suspend fun openOutcome(pkg: String, at: Instant, outcome: OpenOutcome)

    suspend fun suggestionDone(suggestionId: String, at: Instant)
}

class RoomCardRecorder(private val repository: LocalRepository) : CardRecorder {
    override suspend fun shown(interventionId: InterventionId, variantId: String, at: Instant): Long =
        repository.recordInterventionShow(InterventionShow(interventionId, variantId, at, dismissed = false))

    override suspend fun rated(showId: Long, rating: InterventionRating?) =
        repository.rateInterventionShow(showId, rating)

    override suspend fun dismissed(showId: Long) = repository.markInterventionShowDismissed(showId)

    override suspend fun openOutcome(pkg: String, at: Instant, outcome: OpenOutcome) {
        repository.recordOpen(OpenEvent(pkg, at, outcome))
    }

    override suspend fun suggestionDone(suggestionId: String, at: Instant) {
        repository.recordSuggestionDone(SuggestionDone(suggestionId, at))
    }
}
