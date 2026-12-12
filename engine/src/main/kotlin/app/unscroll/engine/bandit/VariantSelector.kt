package app.unscroll.engine.bandit

import app.unscroll.engine.config.BanditConfig
import app.unscroll.engine.interventions.InterventionId
import kotlin.random.Random

/** What the bandit has learned about one variant. [alpha] counts "helped", [beta] counts "not helped", from 1. */
data class BanditArm(val interventionId: InterventionId, val variantId: String, val alpha: Int = 1, val beta: Int = 1) {
    init {
        require(alpha >= 1 && beta >= 1) { "alpha and beta start at 1" }
    }
}

/**
 * Everything the selector needs to continue after a restart.
 *
 * @property recent variant ids already shown per intervention, oldest first.
 */
data class BanditState(
    val arms: List<BanditArm> = emptyList(),
    val recent: Map<InterventionId, List<String>> = emptyMap()
)

/**
 * Thompson sampling over one Beta(α,β) per (intervention, variant), with a novelty penalty: up to
 * `bandit.noveltyWindow` recently shown variants sit out, as long as [MIN_CANDIDATES] stay eligible, so that
 * ratings still have an effect. With a window of at least 1, a variant is never shown twice in a row when there
 * is another one.
 *
 * Safe to call from several threads: the service picks while the UI rewards.
 */
class VariantSelector(private val config: BanditConfig, private val random: Random) {
    private val arms = LinkedHashMap<Pair<InterventionId, String>, BanditArm>()

    /** Distinct variant ids per intervention, the latest shown last. */
    private val recent = HashMap<InterventionId, List<String>>()

    /** Picks the variant to show and remembers that it was shown. */
    @Synchronized
    fun pick(id: InterventionId, variants: List<String>): String {
        val all = variants.distinct()
        require(all.isNotEmpty()) { "No variants for $id" }

        val shown = recent[id].orEmpty()
        val excluded = shown.filter { it in all }.takeLast(exclusionCount(all.size)).toSet()
        val picked = all.filterNot { it in excluded }
            .map { variant -> variant to sample(id, variant) }
            .maxBy { (_, score) -> score }
            .first

        recent[id] = shown - picked + picked
        return picked
    }

    /** Records a rating or a dismissal of a shown variant. */
    @Synchronized
    fun reward(id: InterventionId, variant: String, helped: Boolean) {
        val arm = arm(id, variant)
        arms[id to variant] = if (helped) arm.copy(alpha = arm.alpha + 1) else arm.copy(beta = arm.beta + 1)
    }

    @Synchronized
    fun export(): BanditState = BanditState(arms.values.toList(), recent.toMap())

    /** Replaces the current state with [state]. */
    @Synchronized
    fun restore(state: BanditState) {
        arms.clear()
        state.arms.forEach { arms[it.interventionId to it.variantId] = it }
        recent.clear()
        // Keeps the latest occurrence of each id, so a plain history of shows can be passed in.
        state.recent.forEach { (id, shown) -> recent[id] = shown.asReversed().distinct().asReversed() }
    }

    private fun arm(id: InterventionId, variant: String) = arms[id to variant] ?: BanditArm(id, variant)

    private fun sample(id: InterventionId, variant: String): Double {
        val arm = arm(id, variant)
        return random.nextBeta(arm.alpha, arm.beta)
    }

    private fun exclusionCount(size: Int): Int {
        // With two variants there is no choice left, but alternating still avoids an immediate repeat.
        val most = if (size > MIN_CANDIDATES) size - MIN_CANDIDATES else size - 1
        return config.noveltyWindow.coerceIn(0, most)
    }

    private companion object {
        const val MIN_CANDIDATES = 2
    }
}
