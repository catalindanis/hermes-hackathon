package app.unscroll.engine.progress

import kotlin.test.assertEquals
import org.junit.Test

class WeeklyGainTest {
    @Test
    fun roundsMinutesGainedToTheNearestHalfHour() {
        val cases = mapOf(0 to 0, 14 to 0, 15 to 1, 30 to 1, 44 to 1, 45 to 2, 100 to 3, 105 to 4)

        cases.forEach { (gained, halfHours) ->
            assertEquals(halfHours, WeeklyGain.halfHours(500 - gained, 500), "$gained")
        }
    }

    @Test
    fun aWeekWithMoreTimeGivesZero() {
        assertEquals(0, WeeklyGain.halfHours(thisWeekMinutes = 600, lastWeekMinutes = 300))
    }
}
