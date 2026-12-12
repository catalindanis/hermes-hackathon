package app.unscroll.engine.config

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class AppConfigParserTest {
    private val defaultsJson = checkNotNull(javaClass.getResource("/config/defaults.json")).readText()

    @Test
    fun parsesDocumentedValues() {
        val config = AppConfigParser.parse(defaultsJson)

        assertEquals(listOf("com.instagram.android", "com.zhiliaoapp.musically"), config.targets.defaultPackages)
        assertEquals(0.25, config.friction.weights.opens)
        assertEquals(0.55, config.fade.maxAlpha)
        assertEquals(3, config.openPause.minSeconds)
        assertEquals(8, config.openPause.maxSeconds)
        assertEquals(6, config.group.maxMembers)
        assertEquals(60, config.demo.timeScale)
    }

    @Test
    fun kotlinDefaultsMatchTheJson() {
        assertEquals(AppConfig(), AppConfigParser.parse(defaultsJson))
    }

    @Test
    fun testCopyMatchesTheAppAsset() {
        // Gradle runs tests with the module folder as the working directory.
        val asset = File("../app/src/main/assets/config/defaults.json").readText()

        assertEquals(asset.lines(), defaultsJson.lines())
    }

    @Test
    fun missingKeysFallBackToDefaults() {
        val config = AppConfigParser.parse("""{ "plan.weeks": 4 }""")

        assertEquals(AppConfig(plan = PlanConfig(weeks = 4)), config)
    }

    @Test
    fun unknownKeysAreIgnored() {
        assertEquals(AppConfig(), AppConfigParser.parse("""{ "not.a.key": true }"""))
    }

    @Test
    fun rejectsTextThatIsNotAJsonObject() {
        assertFailsWith<IllegalArgumentException> { AppConfigParser.parse("[1, 2]") }
        assertFailsWith<IllegalArgumentException> { AppConfigParser.parse("not json {") }
    }
}
