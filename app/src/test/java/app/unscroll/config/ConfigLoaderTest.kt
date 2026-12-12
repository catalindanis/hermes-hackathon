package app.unscroll.config

import app.unscroll.data.remote.RemoteError
import app.unscroll.engine.config.AppConfig
import java.io.File
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConfigLoaderTest {
    @get:Rule val folder = TemporaryFolder()

    private val defaults =
        """{"fade.startMinutes": 16, "stoppingPoint.minutes": 26, "haptic.intervalMinutes": 11}"""

    private val file by lazy { File(folder.root, "app_config.json") }

    private fun loader(readDefaults: () -> String = { defaults }) = ConfigLoader(readDefaults, RemoteConfigCache(file))

    private fun values(vararg pairs: Pair<String, Int>): Map<String, JsonElement> =
        pairs.associate { it.first to JsonPrimitive(it.second) }

    @Test
    fun remoteBeatsDefaultsAndUserOverridesBeatRemote() = runTest {
        loader().refresh { Result.success(values("stoppingPoint.minutes" to 40, "haptic.intervalMinutes" to 20)) }

        val loader = loader()
        val config = loader.withUserOverrides(loader.base(), values("haptic.intervalMinutes" to 30))

        assertEquals(16, config.fade.startMinutes)
        assertEquals(40, config.stoppingPoint.minutes)
        assertEquals(30, config.haptic.intervalMinutes)
    }

    @Test
    fun aBadRemoteValueKeepsTheDefault() {
        file.writeText("""{"stoppingPoint.minutes": "soon", "haptic.intervalMinutes": 0, "unknown.key": 1}""")

        val config = loader().base()

        assertEquals(26, config.stoppingPoint.minutes)
        assertEquals(11, config.haptic.intervalMinutes)
    }

    @Test
    fun anEmptyRemoteTargetListKeepsTheDefault() {
        file.writeText("""{"targets.defaultPackages": []}""")

        assertEquals(AppConfig().targets, loader().base().targets)
    }

    @Test
    fun aMissingOrBrokenCacheGivesTheDefaults() {
        assertEquals(26, loader().base().stoppingPoint.minutes)

        file.writeText("not json {")

        assertEquals(26, loader().base().stoppingPoint.minutes)
    }

    @Test
    fun brokenDefaultsFallBackToTheBuiltInOnes() {
        assertEquals(AppConfig(), loader(readDefaults = { error("no asset") }).base())
    }

    @Test
    fun aFailedFetchKeepsTheCachedCopy() = runTest {
        loader().refresh { Result.success(values("stoppingPoint.minutes" to 40)) }

        loader().refresh { Result.failure(RemoteError(RemoteError.Kind.NETWORK)) }

        assertEquals(40, loader().base().stoppingPoint.minutes)
    }

    @Test
    fun aRowRemovedRemotelyGoesBackToTheDefault() = runTest {
        loader().refresh { Result.success(values("stoppingPoint.minutes" to 40)) }

        loader().refresh { Result.success(emptyMap()) }

        assertEquals(26, loader().base().stoppingPoint.minutes)
    }
}
