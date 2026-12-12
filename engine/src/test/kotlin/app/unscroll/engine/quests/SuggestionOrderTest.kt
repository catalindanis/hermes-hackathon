package app.unscroll.engine.quests

import app.unscroll.engine.catalog.CatalogParser
import java.io.File
import kotlin.test.assertEquals
import org.junit.Test

class SuggestionOrderTest {
    private val suggestions =
        CatalogParser.suggestions(File("../app/src/main/assets/catalog/suggestions.json").readText()).suggestions

    private fun ids(hobby: String?) = SuggestionOrder.forHobby(suggestions, hobby).map { it.id }

    @Test
    fun everyOnboardingHobbyPutsItsSuggestionFirst() {
        val first = listOf("reading", "walking", "drawing", "music", "cooking").associateWith { ids(it).first() }

        assertEquals(
            mapOf(
                "reading" to "book_page",
                "walking" to "walk",
                "drawing" to "hobby_step",
                "music" to "hobby_step",
                "cooking" to "hobby_step"
            ),
            first
        )
    }

    @Test
    fun theRestKeepTheCatalogOrder() {
        assertEquals(listOf("book_page", "stretch", "water", "text_friend", "walk", "hobby_step"), ids("reading"))
    }

    @Test
    fun noOrUnknownHobbyKeepsTheCatalogOrder() {
        val catalogOrder = suggestions.map { it.id }

        assertEquals(catalogOrder, ids(null))
        assertEquals(catalogOrder, ids("sailing"))
    }
}
