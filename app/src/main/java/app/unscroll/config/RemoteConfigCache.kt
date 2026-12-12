package app.unscroll.config

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The last fetched `app_config`, kept in [file] so it can be read without waiting at startup. */
class RemoteConfigCache(private val file: File) {
    /** Empty when nothing is cached yet or the file is broken. */
    fun read(): Map<String, JsonElement> =
        runCatching { Json.parseToJsonElement(file.readText()).jsonObject }.getOrDefault(emptyMap())

    /** Replaces the cache. A write that is cut off leaves the previous copy in place. */
    @Throws(IOException::class)
    fun write(values: Map<String, JsonElement>) {
        val temp = File("${file.path}.tmp")
        temp.writeText(JsonObject(values).toString())
        Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }
}
