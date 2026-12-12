package app.unscroll.data.local.model

import app.unscroll.engine.interventions.InterventionId
import java.time.Instant
import java.time.LocalDate

// App-side types for local data the engine has no type for yet. They never leave the device.

enum class InterventionRating { HELPED, ANNOYING }

data class InterventionShow(
    val interventionId: InterventionId,
    val variantId: String,
    val at: Instant,
    val dismissed: Boolean,
    val rating: InterventionRating? = null,
    val id: Long = 0
)

/** Beta(alpha, beta) state of one bandit variant. */
data class BanditArm(val interventionId: InterventionId, val variantId: String, val alpha: Double, val beta: Double)

data class SuggestionDone(val suggestionId: String, val at: Instant, val id: Long = 0)

data class QuestProgress(val questId: String, val weekStart: LocalDate, val count: Int)

data class DailySummary(
    val date: LocalDate,
    val appMinutes: Map<String, Int>,
    val intentionalOpens: Int,
    val totalOpens: Int
)
