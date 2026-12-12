package app.unscroll.engine.goals

import app.unscroll.engine.catalog.CategoryCatalog
import java.time.LocalTime
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Reads goal params and fails with a message that names the bad one. */
internal object GoalParams {
    fun string(params: JsonObject, key: String): String {
        val value = params[key] as? JsonPrimitive
        require(value != null && value.isString) { "Goal param '$key' is missing or not a string" }
        return value.content
    }

    fun int(params: JsonObject, key: String): Int {
        val value = (params[key] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
        return requireNotNull(value) { "Goal param '$key' is missing or not a whole number" }
    }

    /** A time of day written as `HH:mm`. */
    fun time(params: JsonObject, key: String): LocalTime {
        val text = string(params, key)
        return try {
            LocalTime.parse(text)
        } catch (e: DateTimeParseException) {
            throw IllegalArgumentException("Goal param '$key' is not a time like 23:00: $text", e)
        }
    }

    /** The packages of the category named by `params.category`. */
    fun categoryPackages(params: JsonObject, categories: CategoryCatalog): Set<String> {
        val id = string(params, "category")
        val packages = categories.packages(id)
        require(packages.isNotEmpty()) { "Unknown category '$id'" }
        return packages
    }
}
