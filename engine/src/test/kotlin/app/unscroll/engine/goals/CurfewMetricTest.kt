package app.unscroll.engine.goals

import app.unscroll.engine.time.FakeClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class CurfewMetricTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val curfew = CurfewMetric(FakeClock(zone = zone))
    private val night = params("""{ "from": "23:00", "to": "05:00" }""")
    private val afternoon = params("""{ "from": "14:00", "to": "16:00" }""")

    private fun at(time: String, date: LocalDate = DAY): Instant =
        date.atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    private fun isMet(vararg active: Pair<Instant, Instant>, params: String = "night") =
        curfew.isMet(day(active = active.toList()), emptyList(), if (params == "night") night else afternoon)

    @Test
    fun metWithNoActivityInTheWindow() {
        assertTrue(isMet())
        assertTrue(isMet(at("05:00") to at("22:59")))
    }

    @Test
    fun crossingMidnightCatchesTheLateEvening() {
        assertFalse(isMet(at("23:30") to at("23:40")))
        assertFalse(isMet(at("22:50") to at("23:01")))
    }

    @Test
    fun crossingMidnightCatchesTheEarlyMorningOfTheSameDay() {
        assertFalse(isMet(at("00:10") to at("00:20")))
        assertFalse(isMet(at("04:59") to at("05:10")))
    }

    @Test
    fun theNextDaysEarlyMorningBelongsToTheNextDay() {
        val nextDay = DAY.plusDays(1)

        assertTrue(isMet(at("00:30", nextDay) to at("01:00", nextDay)))
    }

    @Test
    fun aWindowEndingAtMidnightIgnoresTheNightBefore() {
        val untilMidnight = params("""{ "from": "22:00", "to": "00:00" }""")
        val fromLastNight = at("23:50", DAY.minusDays(1)) to at("01:00")

        assertTrue(curfew.isMet(day(active = listOf(fromLastNight)), emptyList(), untilMidnight))
        assertFalse(curfew.isMet(day(active = listOf(at("22:30") to at("22:40"))), emptyList(), untilMidnight))
    }

    @Test
    fun anIntervalFromTheNightBeforeCountsInTheMorning() {
        assertFalse(isMet(at("23:50", DAY.minusDays(1)) to at("01:00")))
    }

    @Test
    fun touchingTheEdgeIsNotAnOverlap() {
        assertTrue(isMet(at("22:00") to at("23:00"), at("05:00") to at("06:00")))
    }

    @Test
    fun usesTheClockZoneNotUtc() {
        // 21:30 UTC is 23:30 in Bucharest in December.
        val utc = DAY.atTime(21, 30).atZone(ZoneId.of("UTC")).toInstant()

        assertFalse(isMet(utc to utc.plusSeconds(60)))
    }

    @Test
    fun aWindowInsideTheDay() {
        assertFalse(isMet(at("15:00") to at("15:05"), params = "afternoon"))
        assertTrue(isMet(at("23:30") to at("23:40"), params = "afternoon"))
    }

    @Test
    fun badTimesFail() {
        listOf(
            """{ "from": "23:00" }""",
            """{ "from": "11pm", "to": "05:00" }""",
            """{ "from": "23:00", "to": "23:00" }"""
        ).forEach { json ->
            assertFailsWith<IllegalArgumentException>(json) { curfew.isMet(day(), emptyList(), params(json)) }
        }
    }
}
