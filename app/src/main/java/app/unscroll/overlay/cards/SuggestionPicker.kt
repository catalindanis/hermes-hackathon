package app.unscroll.overlay.cards

import app.unscroll.engine.catalog.Suggestion
import app.unscroll.engine.catalog.SuggestionCatalog
import kotlin.random.Random

/** Picks the soft landing suggestion. Uniform over the catalog; the injected [random] keeps tests deterministic. */
class SuggestionPicker(private val catalog: SuggestionCatalog, private val random: Random) {
    fun pick(): Suggestion? = catalog.suggestions.randomOrNull(random)
}
