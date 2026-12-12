package app.unscroll.engine.quests

import app.unscroll.engine.catalog.Suggestion

/** The order suggestions are listed in. */
object SuggestionOrder {
    /** The suggestions that fit [hobby] come first. Otherwise the catalog order is kept. */
    fun forHobby(suggestions: List<Suggestion>, hobby: String?): List<Suggestion> =
        suggestions.sortedByDescending { hobby != null && hobby in it.hobbies }
}
