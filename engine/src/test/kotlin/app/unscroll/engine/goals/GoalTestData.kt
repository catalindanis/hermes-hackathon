package app.unscroll.engine.goals

import app.unscroll.engine.catalog.AppCategory
import app.unscroll.engine.catalog.CategoryCatalog
import app.unscroll.engine.model.DayUsage
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal const val INSTAGRAM = "com.instagram.android"
internal const val TIKTOK = "com.zhiliaoapp.musically"
internal const val NOTES = "com.example.notes"

internal val DAY: LocalDate = LocalDate.of(2026, 12, 9)

internal val CATEGORIES = CategoryCatalog(listOf(AppCategory("social", listOf(INSTAGRAM, TIKTOK))))

internal fun params(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

internal fun day(
    minutes: Map<String, Int> = emptyMap(),
    date: LocalDate = DAY,
    active: List<Pair<Instant, Instant>> = emptyList()
) = DayUsage(date, minutes, active)
