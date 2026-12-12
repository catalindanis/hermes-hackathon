package app.unscroll.engine.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

object AppConfigParser {
    /**
     * Parses the flat-key config format. Missing keys keep the defaults of [AppConfig], and so do values
     * of the wrong type or out of range (see [ConfigOverrides]), including unquoted words such as `abc`,
     * which the JSON library accepts.
     *
     * @throws IllegalArgumentException if [json] is not a JSON object.
     */
    fun parse(json: String): AppConfig = ConfigOverrides.merge(AppConfig(), Json.parseToJsonElement(json).jsonObject)
}
