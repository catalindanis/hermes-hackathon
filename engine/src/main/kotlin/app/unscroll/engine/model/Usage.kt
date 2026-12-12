package app.unscroll.engine.model

import java.time.Instant
import java.time.LocalDate

/** What the person did after opening a target app. */
enum class OpenOutcome { DISMISSED, INTENTIONAL, IGNORED }

/** One opening of a target app. [id] is 0 until the local database assigns one. */
data class OpenEvent(val pkg: String, val at: Instant, val outcome: OpenOutcome, val id: Long = 0)

/** One continuous use of a target app. A null [end] means the session is still running. */
data class Session(val pkg: String, val start: Instant, val end: Instant?, val id: Long = 0)

/** Usage of one calendar day. It stays on the device. */
data class DayUsage(
    val date: LocalDate,
    val appMinutes: Map<String, Int>,
    /**
     * Periods with the screen interactive or any app in the foreground. It holds every period that overlaps
     * the day, including one that started the evening before; clipping them to the day is optional.
     */
    val activeIntervals: List<Pair<Instant, Instant>>
)

/** Minutes of the day spent in [packages] together. */
fun DayUsage.minutesIn(packages: Set<String>): Int = appMinutes.filterKeys { it in packages }.values.sum()
