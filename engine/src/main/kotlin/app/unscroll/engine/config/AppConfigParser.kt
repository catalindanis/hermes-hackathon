package app.unscroll.engine.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

object AppConfigParser {
    /**
     * Parses the flat-key config format. Missing keys keep the defaults of [AppConfig].
     *
     * @throws IllegalArgumentException if [json] is not a JSON object.
     */
    fun parse(json: String): AppConfig = ConfigOverrides.merge(AppConfig(), Json.parseToJsonElement(json).jsonObject)
}
