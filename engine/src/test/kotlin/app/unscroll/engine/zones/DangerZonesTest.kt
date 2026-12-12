package app.unscroll.engine.zones

import app.unscroll.engine.config.ZonesConfig
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import org.junit.Test

class DangerZonesTest {
    private val utc = ZoneOffset.UTC

    // 2 March 2026 is a Monday.
    private val monday = LocalDateTime.of(2026, 3, 2, 0, 0)

    private fun at(day: Long, hour: Int, minute: Int = 0, zone: ZoneId = utc) =
        monday.plusDays(day).withHour(hour).withMinute(minute).atZone(zone).toInstant()

    private fun session(day: Long, hour: Int, minutes: Long, pkg: String = APP) =
        Session(pkg, start = at(day, hour), end = at(day, hour).plusSeconds(minutes * 60))

    private fun open(day: Long, hour: Int) = OpenEvent(APP, at(day, hour, 1), OpenOutcome.INTENTIONAL)

    private fun compute(
        sessions: List<Session>,
        config: ZonesConfig = ZonesConfig(),
        opens: List<OpenEvent> = emptyList()
    ) = DangerZones.compute(opens, sessions, config, utc)

    @Test
    fun longEveningScrollsBecomeTheDangerZone() {
        // Two weeks of short morning and lunch checks, and a long scroll every Friday evening.
        val sessions = (0L until 14L).flatMap { day ->
            listOfNotNull(
                session(day, hour = 8, minutes = 4),
                session(day, hour = 13, minutes = 6),
                session(day, hour = 21, minutes = 45).takeIf { day % 7 == 4L }
            )
        }

        val zones = compute(sessions, ZonesConfig(topN = 1))

        assertEquals(setOf(ZoneKey(DayOfWeek.FRIDAY, 21, APP)), zones)
    }

    @Test
    fun keepsOnlyBucketsAtOrAboveThePercentile() {
        val sessions = listOf(1, 2, 3, 4).map { session(day = 0, hour = it, minutes = it * 10L) }

        val zones = compute(sessions, ZonesConfig(topN = 10, minPercentile = 0.75))

        assertEquals(listOf(3, 4), zones.map { it.hour }.sorted())
    }

    @Test
    fun keepsAtMostTopN() {
        val sessions = listOf(1, 2, 3, 4).map { session(day = 0, hour = it, minutes = it * 10L) }

        val zones = compute(sessions, ZonesConfig(topN = 3, minPercentile = 0.0))

        assertEquals(listOf(2, 3, 4), zones.map { it.hour }.sorted())
    }

    @Test
    fun opensDecideBetweenEqualBuckets() {
        val sessions = listOf(session(day = 0, hour = 9, minutes = 20), session(day = 0, hour = 18, minutes = 20))
        val opens = listOf(open(0, 9), open(0, 18), open(0, 18))

        val zones = compute(sessions, ZonesConfig(topN = 1), opens)

        assertEquals(setOf(ZoneKey(DayOfWeek.MONDAY, 18, APP)), zones)
    }

    @Test
    fun aSessionAcrossHoursAndMidnightIsSplit() {
        val sessions = listOf(Session(APP, start = at(0, 23, 50), end = at(1, 0, 30)))

        val zones = compute(sessions, ZonesConfig(topN = 1, minPercentile = 0.0))

        assertEquals(setOf(ZoneKey(DayOfWeek.TUESDAY, 0, APP)), zones)
    }

    @Test
    fun appsHaveSeparateBuckets() {
        val sessions = listOf(
            session(day = 0, hour = 20, minutes = 30),
            session(day = 0, hour = 20, minutes = 30, pkg = "other.app")
        )

        val zones = compute(sessions)

        assertEquals(
            setOf(ZoneKey(DayOfWeek.MONDAY, 20, APP), ZoneKey(DayOfWeek.MONDAY, 20, "other.app")),
            zones
        )
    }

    @Test
    fun hoursAreLocalInTheGivenZone() {
        // India is 5:30 ahead of UTC, so local hours don't start on a UTC hour.
        val zone = ZoneId.of("Asia/Kolkata")
        val start = at(0, 21, 40, zone)
        val sessions = listOf(Session(APP, start, end = start.plusSeconds(60 * 60)))

        val zones = DangerZones.compute(emptyList(), sessions, ZonesConfig(topN = 1), zone)

        assertEquals(setOf(ZoneKey(DayOfWeek.MONDAY, 22, APP)), zones)
    }

    @Test(timeout = 2_000)
    fun aHalfHourClockChangeDoesNotStallTheSplit() {
        // On 5 April 2026, Lord Howe Island goes from 02:00 back to 01:30. This starts at the second 01:45.
        val zone = ZoneId.of("Australia/Lord_Howe")
        val start = Instant.parse("2026-04-04T15:15:00Z")
        val sessions = listOf(Session(APP, start, end = start.plusSeconds(30 * 60)))

        val zones = DangerZones.compute(emptyList(), sessions, ZonesConfig(minPercentile = 0.0), zone)

        assertEquals(setOf(ZoneKey(DayOfWeek.SUNDAY, 1, APP), ZoneKey(DayOfWeek.SUNDAY, 2, APP)), zones)
    }

    @Test
    fun runningAndEmptySessionsAreIgnored() {
        val sessions = listOf(Session(APP, start = at(0, 9), end = null), session(day = 0, hour = 10, minutes = 0))

        assertEquals(emptySet(), compute(sessions))
    }

    private companion object {
        const val APP = "social.app"
    }
}
