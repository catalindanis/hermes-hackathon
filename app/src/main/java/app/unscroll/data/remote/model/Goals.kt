package app.unscroll.data.remote.model

import java.time.LocalDate
import kotlinx.serialization.json.JsonObject

/**
 * A row of `goal_templates`. [metricType] and [params] are what `GoalMetricRegistry` evaluates on the device, and
 * [titleKey] is a string key (the text lives in `strings.xml`). [params] is catalog data set by the team, never data
 * about the person: a threshold or a package from the template is read here, and nothing like it is ever sent back.
 */
data class GoalTemplate(
    val id: String,
    val metricType: String,
    val params: JsonObject,
    val titleKey: String,
    val defaultDurationDays: Int,
    val defaultRequiredDays: Int
)

enum class GoalStatus {
    ACTIVE,
    SUCCEEDED,
    ENDED
}

/** A goal a group started from a template. [params] are the template's params with any numeric overrides applied. */
data class Goal(
    val id: String,
    val groupId: String,
    val templateId: String,
    val metricType: String?,
    val params: JsonObject,
    val startDate: LocalDate,
    val durationDays: Int,
    val requiredDays: Int,
    val successRule: String,
    val status: GoalStatus
) {
    /** The last day a result can be submitted for (the server rejects days outside the window). */
    val lastDay: LocalDate get() = startDate.plusDays(durationDays - 1L)

    /** Whether [day] is inside the goal's window. */
    operator fun contains(day: LocalDate): Boolean = !day.isBefore(startDate) && !day.isAfter(lastDay)
}
