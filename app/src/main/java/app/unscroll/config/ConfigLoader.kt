package app.unscroll.config

import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.config.AppConfigParser
import app.unscroll.engine.config.ConfigOverrides
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonElement

/**
 * Builds [AppConfig] in layers: the bundled defaults, then the cached remote `app_config`, then the person's own
 * overrides. A later layer wins, and a value it can't use keeps the one below (see [ConfigOverrides]).
 */
class ConfigLoader(
    private val readDefaults: () -> String,
    private val cache: RemoteConfigCache,
    private val logFailure: (String, Exception) -> Unit = { _, _ -> }
) {
    /** Defaults and the cached remote values. Never fails and never touches the network. */
    fun base(): AppConfig {
        val defaults = try {
            AppConfigParser.parse(readDefaults())
        } catch (e: Exception) {
            // The Kotlin defaults match the bundled file.
            logFailure("Could not read the default config", e)
            AppConfig()
        }
        return ConfigOverrides.merge(defaults, cache.read())
    }

    fun withUserOverrides(base: AppConfig, overrides: Map<String, JsonElement>): AppConfig =
        ConfigOverrides.merge(base, overrides)

    /** Caches what [fetch] returns, for the next launch. A failure keeps the cached copy. */
    suspend fun refresh(fetch: suspend () -> Result<Map<String, JsonElement>>) {
        try {
            cache.write(fetch().getOrThrow())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFailure("Could not refresh the remote config", e)
        }
    }
}
