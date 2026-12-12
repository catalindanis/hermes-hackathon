package app.unscroll.engine.insights

import app.unscroll.engine.config.InsightsConfig
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class InsightCatalogParserTest {
    // Gradle runs tests with the module folder as the working directory.
    private val shipped = InsightCatalogParser.parse(File("../app/src/main/assets/catalog/insights.json").readText())

    @Test
    fun everyRuleHasAnExperimentAndNoneIsOrphaned() {
        val ruleIds = InsightRuleRegistry.create(InsightsConfig()).map { it.id }.toSet()

        assertEquals(ruleIds, shipped.experiments.mapNotNull { it.insightId }.toSet())
    }

    @Test
    fun everyTextKeyIsAStringResource() {
        val strings = File("../app/src/main/res/values/strings.xml").readText()

        val missing = shipped.experiments.map { it.textKey }.filterNot { "name=\"$it\"" in strings }

        assertEquals(emptyList(), missing)
    }

    @Test
    fun rejectsInvalidCatalogs() {
        val tied = """{ "id": "a", "textKey": "k", "insightId": "x" }"""
        val general = """{ "id": "a", "textKey": "k" }"""

        assertFailsWith<IllegalArgumentException> { InsightCatalogParser.parse("not json") }
        assertFailsWith<IllegalArgumentException> { InsightCatalogParser.parse("""{ "experiments": [$tied] }""") }
        assertFailsWith<IllegalArgumentException> {
            InsightCatalogParser.parse("""{ "experiments": [$general, $general] }""")
        }
    }
}
