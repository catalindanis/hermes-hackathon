package app.unscroll.overlay.cards

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.unscroll.engine.catalog.CatalogParser
import app.unscroll.engine.catalog.SuggestionCatalog
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The real catalogs in assets/: every key a card shows has a string, and the soft landing fills one in. */
@RunWith(RobolectricTestRunner::class)
class CatalogStringsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val keys = StringKeys(context)

    private fun asset(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }

    @Test
    fun everyPromptAndSuggestionKeyHasAString() {
        val prompts = CatalogParser.prompts(asset("catalog/prompts.json")).prompts
        val suggestions = CatalogParser.suggestions(asset("catalog/suggestions.json")).suggestions
        val missing = (prompts.map { it.textKey } + suggestions.map { it.nextKey })
            .filter { keys.resId(it) == 0 }
        assertEquals(emptyList(), missing)
    }

    @Test
    fun softLandingPromptTakesTheSuggestion() {
        val text = context.getString(
            keys.resId("prompt_landing_next_thing"),
            context.getString(keys.resId("suggestion_water_next"))
        )
        assertEquals("Here's your next thing: a glass of water", text)
    }

    @Test
    fun suggestionPickerIsDeterministicForASeed() {
        val catalog: SuggestionCatalog = CatalogParser.suggestions(asset("catalog/suggestions.json"))
        val first = List(5) { SuggestionPicker(catalog, Random(7)).pick() }
        assertTrue(first.distinct().size == 1)
        assertTrue(first.first() in catalog.suggestions)
    }
}
