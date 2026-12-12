package app.unscroll.engine.catalog

import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenOutcome
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

class CatalogParserTest {
    // Gradle runs tests with the module folder as the working directory.
    private fun asset(name: String) = File("../app/src/main/assets/catalog/$name.json").readText()

    private val prompts = CatalogParser.prompts(asset("prompts"))
    private val suggestions = CatalogParser.suggestions(asset("suggestions"))
    private val quests = CatalogParser.quests(asset("quests"))
    private val categories = CatalogParser.categories(asset("categories"))

    private val strings: Map<String, String> =
        Regex("""<string name="([^"]+)">(.*?)</string>""")
            .findAll(File("../app/src/main/res/values/strings.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }

    private val textKeys = prompts.prompts.map { it.textKey } +
        suggestions.suggestions.flatMap { listOf(it.titleKey, it.nextKey) } +
        quests.quests.map { it.titleKey }

    @Test
    fun everyCardInterventionHasAtLeastThreePrompts() {
        val cards = listOf(
            InterventionId.OPEN_PAUSE,
            InterventionId.WIND_DOWN,
            InterventionId.STOPPING_POINT,
            InterventionId.SOFT_LANDING
        )

        cards.forEach { assertTrue(prompts.variantIds(it).size >= 3, "too few prompts for $it") }
    }

    @Test
    fun shipsTheSuggestions() {
        val expected = setOf("stretch", "water", "text_friend", "walk", "book_page", "hobby_step")

        assertEquals(expected, suggestions.suggestions.map { it.id }.toSet())
    }

    @Test
    fun questsOnlyUseKnownSuggestions() {
        val known = suggestions.suggestions.map { it.id }.toSet()

        assertEquals(emptyList(), quests.quests.flatMap { it.suggestionIds }.filterNot { it in known })
    }

    @Test
    fun aQuestCanCountOpenOutcomes() {
        val letItGo = quests.quests.single { it.id == "let_it_go" }

        assertEquals(OpenOutcome.DISMISSED, letItGo.openOutcome)
        assertEquals(emptyList(), letItGo.suggestionIds)
        assertTrue(quests.quests.filter { it.id != "let_it_go" }.all { it.openOutcome == null })
    }

    @Test
    fun theSocialCategoryHoldsTheDefaultTargets() {
        val social = categories.packages("social")

        assertTrue(social.containsAll(listOf("com.instagram.android", "com.zhiliaoapp.musically")))
        assertEquals(emptySet(), categories.packages("unknown"))
    }

    @Test
    fun everyTextKeyIsAStringResource() {
        assertEquals(emptyList(), textKeys.filterNot { it in strings })
    }

    @Test
    fun softLandingPromptsNameTheSuggestion() {
        val landing = prompts.prompts.filter { it.intervention == InterventionId.SOFT_LANDING }

        landing.forEach { assertTrue("%1\$s" in strings.getValue(it.textKey), it.id) }
    }

    @Test
    fun wordingHasNoGuiltWords() {
        val guilt = Regex("""\b(waste\w*|fail\w*|addict\w*|bad|guilt\w*|shame\w*|should|must|lazy|too much)\b""")

        val harsh = textKeys.map { strings.getValue(it) }.filter { guilt.containsMatchIn(it.lowercase()) }

        assertEquals(emptyList(), harsh)
    }

    @Test
    fun rejectsInvalidCatalogs() {
        val prompt = """{ "id": "a", "intervention": "OPEN_PAUSE", "textKey": "k" }"""
        val unknownKind = """{ "id": "a", "intervention": "NOPE", "textKey": "k" }"""
        val quest = """{ "id": "q", "titleKey": "k", "suggestionIds": [], "weeklyTarget": 1 }"""
        val noKind = """{ "id": "q", "titleKey": "k", "weeklyTarget": 1 }"""
        val unknownOutcome = """{ "id": "q", "titleKey": "k", "openOutcome": "NOPE", "weeklyTarget": 1 }"""
        val noTarget = """{ "id": "q", "titleKey": "k", "suggestionIds": ["a"], "weeklyTarget": 0 }"""

        listOf<() -> Any>(
            { CatalogParser.prompts("not json") },
            { CatalogParser.prompts("""{ "prompts": [] }""") },
            { CatalogParser.prompts("""{ "prompts": [$prompt, $prompt] }""") },
            { CatalogParser.prompts("""{ "prompts": [$unknownKind] }""") },
            { CatalogParser.suggestions("""{ "suggestions": [{ "id": "a" }] }""") },
            { CatalogParser.quests("""{ "quests": [$quest] }""") },
            { CatalogParser.quests("""{ "quests": [$noTarget] }""") },
            { CatalogParser.quests("""{ "quests": [$noKind] }""") },
            { CatalogParser.quests("""{ "quests": [$unknownOutcome] }""") },
            { CatalogParser.categories("""{ "categories": [{ "id": "social", "packages": [] }] }""") }
        ).forEach { parse -> assertFailsWith<IllegalArgumentException> { parse() } }
    }
}
