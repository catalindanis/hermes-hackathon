package app.unscroll.engine.catalog

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Reads the content catalogs in `assets/catalog/`. Every function throws [IllegalArgumentException] if the
 * text is not a valid catalog. `insights.json` has its own parser in `insights/`.
 */
object CatalogParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun prompts(text: String): PromptCatalog = json.decodeFromString(text)

    fun suggestions(text: String): SuggestionCatalog = json.decodeFromString(text)

    fun quests(text: String): QuestCatalog = json.decodeFromString(text)

    fun categories(text: String): CategoryCatalog = json.decodeFromString(text)
}
