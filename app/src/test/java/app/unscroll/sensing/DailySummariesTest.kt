package app.unscroll.sensing

import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import org.junit.Test

class DailySummariesTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val insta = "com.instagram.android"
    private val tiktok = "com.zhiliaoapp.musically"
    private val day = LocalDate.of(2026, 12, 10)

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(zone).toInstant()

    @Test
    fun countsMinutesPerAppAndOpensOfTheDay() {
        val sessions = listOf(
            Session(insta, at(9, 23, 50), at(10, 0, 20)), // only the 20 minutes after midnight count
            Session(insta, at(10, 12), at(10, 12, 30)),
            Session(tiktok, at(10, 20), at(10, 20, 15)),
            Session(tiktok, at(10, 23, 55), at(11, 0, 10)) // 5 minutes before midnight
        )
        val opens = listOf(
            OpenEvent(insta, at(9, 23, 50), OpenOutcome.IGNORED), // previous day
            OpenEvent(insta, at(10, 12), OpenOutcome.INTENTIONAL),
            OpenEvent(tiktok, at(10, 20), OpenOutcome.DISMISSED),
            OpenEvent(tiktok, at(10, 23, 55), OpenOutcome.INTENTIONAL),
            OpenEvent(tiktok, at(11, 0, 1), OpenOutcome.INTENTIONAL) // next day
        )

        val summary = DailySummaries.build(day, sessions, opens, zone, now = at(12, 8))

        assertEquals(
            DailySummary(day, mapOf(insta to 50, tiktok to 20), intentionalOpens = 2, totalOpens = 3),
            summary
        )
    }

    @Test
    fun emptyDayHasNoMinutesAndNoOpens() {
        assertEquals(
            DailySummary(day, emptyMap(), 0, 0),
            DailySummaries.build(day, emptyList(), emptyList(), zone, at(11, 8))
        )
    }

    @Test
    fun missingDaysStartAfterTheLatestSummaryAndStopBeforeToday() {
        assertEquals(
            listOf(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 9)),
            DailySummaries.missingDays(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 1), today = day)
        )
    }

    @Test
    fun withoutSummariesMissingDaysStartAtTheEarliestData() {
        assertEquals(
            listOf(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 9)),
            DailySummaries.missingDays(null, LocalDate.of(2026, 12, 8), today = day)
        )
    }

    @Test
    fun noMissingDaysWithoutDataOrWhenUpToDate() {
        assertEquals(emptyList(), DailySummaries.missingDays(null, null, day))
        assertEquals(emptyList(), DailySummaries.missingDays(day.minusDays(1), null, day))
        assertEquals(emptyList(), DailySummaries.missingDays(null, day, day)) // today is never summarized
    }
}
