package app.unscroll.sync

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import org.junit.Test

class GoalSyncSchedulerTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun waitsForTheNextMidnightPlusTheDelay() {
        val delay = GoalSyncScheduler.delayUntilNextRun(Instant.parse("2026-12-16T10:00:00Z"), utc, 10)

        assertEquals(Duration.ofHours(14).plusMinutes(10), delay)
    }

    @Test
    fun justBeforeMidnightWaitsOnlyForTheDelay() {
        val delay = GoalSyncScheduler.delayUntilNextRun(Instant.parse("2026-12-16T23:59:00Z"), utc, 10)

        assertEquals(Duration.ofMinutes(11), delay)
    }

    @Test
    fun exactlyAtMidnightWaitsAFullDay() {
        val delay = GoalSyncScheduler.delayUntilNextRun(Instant.parse("2026-12-16T00:00:00Z"), utc, 0)

        assertEquals(Duration.ofDays(1), delay)
    }

    @Test
    fun followsTheLocalDayOnTheDayTheClocksChange() {
        // Bucharest moves its clocks forward at 03:00 on 29 March 2026, so that day has 23 hours.
        val bucharest = ZoneId.of("Europe/Bucharest")
        val delay = GoalSyncScheduler.delayUntilNextRun(Instant.parse("2026-03-28T22:30:00Z"), bucharest, 10)

        assertEquals(Duration.ofHours(22).plusMinutes(30 + 10), delay)
    }
}
