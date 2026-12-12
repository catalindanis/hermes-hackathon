package app.unscroll.engine.mandarin

import app.unscroll.engine.config.MandarinConfig
import app.unscroll.engine.config.ProgressConfig
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.time.FakeClock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class MandarinGrowthTest {
    private val config = MandarinConfig()

    private fun state(goodDays: Int, week: Int, stored: Int = 0) = MandarinGrowth.state(goodDays, week, stored, config)

    @Test
    fun weekOneIsStageZeroAndAsksForGoodDays() {
        val state = state(goodDays = 0, week = 1)

        assertEquals(0, state.stage)
        assertEquals(3, state.goodDaysToNext)
        assertNull(state.nextStageWeek)
        assertFalse(state.grew)
        assertFalse(state.ripe)
    }

    @Test
    fun theFirstWeekAlreadyAllowsStageOne() {
        assertEquals(1, state(goodDays = 3, week = 1).stage)
    }

    @Test
    fun enoughGoodDaysStillWaitForTheWeek() {
        val state = state(goodDays = 20, week = 3)

        assertEquals(3, state.stage)
        assertNull(state.goodDaysToNext)
        assertEquals(4, state.nextStageWeek)
    }

    @Test
    fun aLateWeekWithoutGoodDaysDoesNotGrow() {
        val state = state(goodDays = 2, week = 8)

        assertEquals(0, state.stage)
        assertEquals(1, state.goodDaysToNext)
        assertNull(state.nextStageWeek)
    }

    @Test
    fun aBadStretchNeverLowersTheStage() {
        val state = state(goodDays = 2, week = 5, stored = 2)

        assertEquals(2, state.stage)
        assertEquals(11, state.goodDaysToNext)
        assertFalse(state.grew)
    }

    @Test
    fun grewOnlyWhenAboveTheStoredStage() {
        assertTrue(state(goodDays = 10, week = 4, stored = 1).grew)
        assertFalse(state(goodDays = 10, week = 4, stored = 2).grew)
    }

    @Test
    fun ripeOnlyFromWeekFourWithTwentyGoodDays() {
        assertFalse(state(goodDays = 50, week = 3).ripe)
        assertFalse(state(goodDays = 19, week = 4).ripe)

        val ripe = state(goodDays = 20, week = 4)

        assertTrue(ripe.ripe)
        assertEquals(4, ripe.stage)
        assertNull(ripe.goodDaysToNext)
        assertNull(ripe.nextStageWeek)
    }

    @Test
    fun aStoredStageOutOfRangeIsClamped() {
        assertEquals(4, state(goodDays = 0, week = 1, stored = 9).stage)
    }

    @Test
    fun goodDaysSinceInstallOverEightWeeksFeedTheStage() {
        val zone = ZoneId.of("Europe/Bucharest")
        val today = LocalDate.of(2026, 12, 12)
        val install = today.minusWeeks(8)
        val clock = FakeClock(today.atTime(15, 0).atZone(zone).toInstant(), zone)
        val progress = ForgivingProgress(ProgressConfig(), clock)
        // Every second day has no time in the target app, which always counts as good.
        val days = (0L until 63L).map { offset ->
            val minutes = if (offset % 2 == 0L) 0 else 90
            DayUsage(install.minusDays(7).plusDays(offset), mapOf("app" to minutes), emptyList())
        }

        val good = progress.goodDays(days, setOf("app"), install, today).count { it.value }

        assertEquals(28, good)
        assertTrue(MandarinGrowth.state(good, planWeek = 9, storedMaxStage = 0, c = config).ripe)
    }
}
