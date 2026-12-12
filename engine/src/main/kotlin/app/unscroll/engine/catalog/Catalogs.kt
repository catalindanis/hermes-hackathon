package app.unscroll.engine.catalog

import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenOutcome
import kotlinx.serialization.Serializable

/** One wording variant of an intervention. [id] is the bandit's variant id, [textKey] a string resource. */
@Serializable
data class Prompt(val id: String, val intervention: InterventionId, val textKey: String)

/** The content of `assets/catalog/prompts.json`. */
@Serializable
data class PromptCatalog(val prompts: List<Prompt>) {
    init {
        requireUniqueIds(prompts.map { it.id }, "Prompt")
    }

    fun variantIds(intervention: InterventionId): List<String> =
        prompts.filter { it.intervention == intervention }.map { it.id }
}

/**
 * Something to do instead of scrolling.
 *
 * @property titleKey string resource for lists, such as "Drink a glass of water".
 * @property nextKey string resource that fits inside a soft landing prompt, such as "a glass of water".
 * @property hobbies hobby ids this suggestion fits; it is listed first for a person with one of them.
 */
@Serializable
data class Suggestion(
    val id: String,
    val titleKey: String,
    val nextKey: String,
    val hobbies: List<String> = emptyList()
)

/** The content of `assets/catalog/suggestions.json`. */
@Serializable
data class SuggestionCatalog(val suggestions: List<Suggestion>) {
    init {
        requireUniqueIds(suggestions.map { it.id }, "Suggestion")
    }
}

/**
 * A weekly goal reached [weeklyTarget] times. Each time is one of [suggestionIds] done, or one open that ended
 * with [openOutcome] (for example [OpenOutcome.DISMISSED]: "close the app when you don't need it").
 */
@Serializable
data class Quest(
    val id: String,
    val titleKey: String,
    val suggestionIds: List<String> = emptyList(),
    val weeklyTarget: Int,
    val openOutcome: OpenOutcome? = null
) {
    init {
        require(suggestionIds.isNotEmpty() || openOutcome != null) { "Quest $id has no suggestions or openOutcome" }
        require(weeklyTarget >= 1) { "Quest $id needs a weeklyTarget of at least 1" }
    }
}

/** The content of `assets/catalog/quests.json`. */
@Serializable
data class QuestCatalog(val quests: List<Quest>) {
    init {
        requireUniqueIds(quests.map { it.id }, "Quest")
    }
}

/** A group of apps, used by category goals. */
@Serializable
data class AppCategory(val id: String, val packages: List<String>) {
    init {
        require(packages.isNotEmpty()) { "Category $id has no packages" }
    }
}

/** The content of `assets/catalog/categories.json`. */
@Serializable
data class CategoryCatalog(val categories: List<AppCategory>) {
    init {
        requireUniqueIds(categories.map { it.id }, "Category")
    }

    fun packages(categoryId: String): Set<String> =
        categories.firstOrNull { it.id == categoryId }?.packages.orEmpty().toSet()
}

private fun requireUniqueIds(ids: List<String>, kind: String) {
    require(ids.isNotEmpty()) { "The $kind catalog is empty" }
    require(ids.distinct().size == ids.size) { "$kind ids must be unique" }
}
