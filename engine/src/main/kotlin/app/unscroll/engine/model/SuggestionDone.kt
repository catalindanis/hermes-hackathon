package app.unscroll.engine.model

import java.time.Instant

/** The person marked a suggestion as done. [id] is 0 until the local database assigns one. */
data class SuggestionDone(val suggestionId: String, val at: Instant, val id: Long = 0)
