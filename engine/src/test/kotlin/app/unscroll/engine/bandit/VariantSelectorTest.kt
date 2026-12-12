package app.unscroll.engine.bandit

import app.unscroll.engine.config.BanditConfig
import app.unscroll.engine.interventions.InterventionId.OPEN_PAUSE
import app.unscroll.engine.interventions.InterventionId.WIND_DOWN
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

class VariantSelectorTest {
    private val five = listOf("a", "b", "c", "d", "e")

    private fun selector(seed: Int = 42, window: Int = 3) = VariantSelector(BanditConfig(window), Random(seed))

    private fun VariantSelector.picks(variants: List<String>, times: Int) = List(times) { pick(OPEN_PAUSE, variants) }

    @Test
    fun aVariantRewardedTwentyTimesIsPickedMostOften() {
        val selector = selector()
        repeat(20) { selector.reward(OPEN_PAUSE, "c", helped = true) }

        val counts = selector.picks(five, 500).groupingBy { it }.eachCount()

        assertEquals("c", counts.maxBy { it.value }.key)
        // The window caps it at every 4th show, which is still well above an equal share of 100.
        assertTrue(counts.getValue("c") > 115, "c was picked ${counts["c"]} times")
    }

    @Test
    fun noVariantIsShownTwiceInARow() {
        for (size in 2..6) {
            val variants = List(size) { "v$it" }
            val selector = selector()
            repeat(20) { selector.reward(OPEN_PAUSE, "v0", helped = true) }

            val picks = selector.picks(variants, 200)

            assertTrue(picks.zipWithNext().all { (a, b) -> a != b }, "repeat with $size variants")
        }
    }

    @Test
    fun theWindowSitsOutWhenEnoughVariantsAreLeft() {
        // Six variants and a window of 3: any four picks in a row are different.
        val picks = selector().picks(List(6) { "v$it" }, 200)

        assertTrue(picks.windowed(4).all { it.distinct().size == 4 })
    }

    @Test
    fun aWindowOfZeroAllowsRepeats() {
        val selector = selector(window = 0)
        repeat(20) { selector.reward(OPEN_PAUSE, "a", helped = true) }

        val picks = selector.picks(five, 50)

        assertTrue(picks.zipWithNext().any { (a, b) -> a == b })
    }

    @Test
    fun aSingleVariantIsAlwaysPicked() {
        assertEquals(List(3) { "a" }, selector().picks(listOf("a"), 3))
    }

    @Test
    fun rejectsNoVariants() {
        assertFailsWith<IllegalArgumentException> { selector().pick(OPEN_PAUSE, emptyList()) }
    }

    @Test
    fun rewardRaisesAlphaOrBetaPerInterventionAndVariant() {
        val selector = selector()
        selector.reward(OPEN_PAUSE, "a", helped = true)
        selector.reward(OPEN_PAUSE, "a", helped = false)
        selector.reward(OPEN_PAUSE, "a", helped = false)
        selector.reward(WIND_DOWN, "a", helped = true)

        val expected = listOf(BanditArm(OPEN_PAUSE, "a", 2, 3), BanditArm(WIND_DOWN, "a", 2, 1))
        assertEquals(expected, selector.export().arms)
    }

    @Test
    fun aRestoredSelectorContinuesTheSameWay() {
        val original = selector()
        repeat(5) { original.reward(OPEN_PAUSE, "b", helped = true) }
        original.picks(five, 7)

        val first = VariantSelector(BanditConfig(), Random(7))
        val second = VariantSelector(BanditConfig(), Random(7))
        first.restore(original.export())
        second.restore(original.export())

        assertEquals(original.export(), first.export())
        assertEquals(first.picks(five, 20), second.picks(five, 20))
    }

    @Test
    fun aRestoredHistoryKeepsTheLatestShowOfEachVariant() {
        val selector = selector()
        selector.restore(BanditState(recent = mapOf(OPEN_PAUSE to listOf("a", "b", "a"))))

        assertEquals(listOf("b", "a"), selector.export().recent[OPEN_PAUSE])
    }

    @Test
    fun theSameSeedGivesTheSamePicks() {
        assertEquals(selector(seed = 1).picks(five, 30), selector(seed = 1).picks(five, 30))
    }
}
