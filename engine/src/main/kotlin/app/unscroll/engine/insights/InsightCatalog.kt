package app.unscroll.engine.insights

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * A small thing to try next week.
 *
 * @property textKey name of the string resource that holds the wording.
 * @property insightId the [InsightRule.id] it follows from, or null when it fits any week.
 */
@Serializable
data class Experiment(val id: String, val textKey: String, val insightId: String? = null)

/** The content of `assets/catalog/insights.json`. */
@Serializable
data class InsightCatalog(val experiments: List<Experiment>) {
    init {
        require(experiments.any { it.insightId == null }) { "The catalog needs an experiment without insightId" }
        require(experiments.distinctBy { it.id }.size == experiments.size) { "Experiment ids must be unique" }
    }
}

object InsightCatalogParser {
    private val json = Json { ignoreUnknownKeys = true }

    /** @throws IllegalArgumentException if [text] is not a valid catalog. */
    fun parse(text: String): InsightCatalog = json.decodeFromString<InsightCatalog>(text)
}
