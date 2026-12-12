package app.unscroll.engine.insights

import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

internal const val APP = "com.instagram.android"
internal const val OTHER_APP = "com.example.notes"

/** A Monday: [day] 0..6 is this week, -7..-1 is last week, and day 7 is "today". */
internal val MONDAY: LocalDate = LocalDate.of(2026, 3, 2)

internal fun date(day: Int): LocalDate = MONDAY.plusDays(day.toLong())

internal fun at(day: Int, hour: Int, zone: ZoneId = ZoneOffset.UTC): Instant =
    date(day).atTime(hour, 0).atZone(zone).toInstant()

internal fun session(day: Int, hour: Int, minutes: Long, pkg: String = APP): Session {
    val start = at(day, hour)
    return Session(pkg, start, start + Duration.ofMinutes(minutes))
}

internal fun opens(day: Int, count: Int, pkg: String = APP): List<OpenEvent> =
    List(count) { OpenEvent(pkg, at(day, 12), OpenOutcome.INTENTIONAL) }

internal fun usage(day: Int, minutes: Int, pkg: String = APP): DayUsage =
    DayUsage(date(day), mapOf(pkg to minutes), emptyList())

internal fun weekData(
    days: List<DayUsage> = emptyList(),
    previousDays: List<DayUsage> = emptyList(),
    sessions: List<Session> = emptyList(),
    opens: List<OpenEvent> = emptyList(),
    zone: ZoneId = ZoneOffset.UTC
) = WeekData(days, previousDays, sessions, opens, zone)
