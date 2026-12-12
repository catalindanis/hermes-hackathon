package app.unscroll.engine.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import org.junit.Test

class DayUsagesTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val date = LocalDate.of(2026, 12, 10)

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(zone).toInstant()

    @Test
    fun sumsMinutesPerAppAndKeepsIntervalsSorted() {
        val sessions = listOf(
            Session("b", at(10, 20), at(10, 20, 30)),
            Session("a", at(10, 9), at(10, 9, 10)),
            Session("a", at(10, 12), at(10, 12, 5))
        )

        val usage = DayUsages.forDate(date, sessions, zone, now = at(11, 0))

        assertEquals(mapOf("a" to 15, "b" to 30), usage.appMinutes)
        assertEquals(listOf(at(10, 9), at(10, 12), at(10, 20)), usage.activeIntervals.map { it.first })
    }

    @Test
    fun cutsSessionsThatCrossMidnight() {
        val sessions = listOf(
            Session("a", at(9, 23, 50), at(10, 0, 20)),
            Session("a", at(10, 23, 45), at(11, 0, 30))
        )

        val usage = DayUsages.forDate(date, sessions, zone, now = at(12, 0))

        assertEquals(mapOf("a" to 35), usage.appMinutes)
        assertEquals(at(10, 0) to at(10, 0, 20), usage.activeIntervals.first())
        assertEquals(at(10, 23, 45) to at(11, 0), usage.activeIntervals.last())
    }

    @Test
    fun runningSessionCountsUpToNow() {
        val usage = DayUsages.forDate(date, listOf(Session("a", at(10, 10), null)), zone, now = at(10, 10, 7))

        assertEquals(mapOf("a" to 7), usage.appMinutes)
        assertEquals(listOf(at(10, 10) to at(10, 10, 7)), usage.activeIntervals)
    }

    @Test
    fun ignoresSessionsOutsideTheDay() {
        val sessions = listOf(Session("a", at(9, 10), at(9, 11)), Session("a", at(11, 10), at(11, 11)))

        val usage = DayUsages.forDate(date, sessions, zone, now = at(12, 0))

        assertEquals(emptyMap(), usage.appMinutes)
        assertEquals(emptyList(), usage.activeIntervals)
    }
}
