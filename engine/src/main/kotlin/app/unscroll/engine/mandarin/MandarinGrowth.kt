package app.unscroll.engine.mandarin

import app.unscroll.engine.config.MandarinConfig

/** @property stage the stage to show, from 0 up to the last one; it never goes below a stage already shown. */
data class MandarinState(
    val stage: Int,
    /** Good days since install, today excluded. */
    val goodDays: Int,
    /** How many more good days the next stage needs. Null when ripe or when only the plan week holds it back. */
    val goodDaysToNext: Int?,
    /** The plan week that allows the next stage, once the good days are there. Null otherwise. */
    val nextStageWeek: Int?,
    /** The stage is higher than the stored one: show the growth, then save [stage]. */
    val grew: Boolean,
    /** At the last stage. */
    val ripe: Boolean
)

/** The mandarin grows with good days, no faster than the plan weeks allow, and never shrinks. */
object MandarinGrowth {
    fun state(goodDays: Int, planWeek: Int, storedMaxStage: Int, c: MandarinConfig): MandarinState {
        val lastStage = c.stageGoodDays.lastIndex
        val computed = minOf(reached(c.stageGoodDays, goodDays), reached(c.stageMinWeek, planWeek))
        val stored = storedMaxStage.coerceIn(0, lastStage)
        val stage = maxOf(computed, stored)
        val ripe = stage == lastStage

        val missingDays = if (ripe) 0 else c.stageGoodDays[stage + 1] - goodDays
        val waitingWeek = if (ripe || missingDays > 0) null else c.stageMinWeek[stage + 1].takeIf { planWeek < it }
        return MandarinState(
            stage = stage,
            goodDays = goodDays,
            goodDaysToNext = missingDays.takeIf { it > 0 },
            nextStageWeek = waitingWeek,
            grew = computed > stored,
            ripe = ripe
        )
    }

    /** The highest index whose requirement [value] meets. */
    private fun reached(requirements: List<Int>, value: Int): Int =
        requirements.indexOfLast { value >= it }.coerceAtLeast(0)
}
