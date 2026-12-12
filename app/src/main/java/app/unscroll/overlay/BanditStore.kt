package app.unscroll.overlay

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.model.BanditArm as StoredArm
import app.unscroll.engine.bandit.BanditArm
import app.unscroll.engine.bandit.BanditState
import app.unscroll.engine.bandit.VariantSelector
import app.unscroll.engine.time.Clock
import app.unscroll.overlay.cards.CardOutcome
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps the [selector]'s learning in Room: restored on start, saved after each reward. Everything stays on the device. */
class BanditStore(private val repository: LocalRepository, val selector: VariantSelector, private val clock: Clock) {
    private val saving = Mutex()

    /** Loads the arms and rebuilds the recently shown variants from `InterventionShow`. Call before the first pick. */
    suspend fun restore() {
        val arms = repository.allBanditArms().map { it.toEngine() }
        val recent = repository.interventionShowsBetween(Instant.EPOCH, clock.now().plusMillis(1))
            .sortedBy { it.at }
            .groupBy({ it.interventionId }, { it.variantId })
        selector.restore(BanditState(arms, recent))
    }

    /** A rating or "I don't need this now": the selector learns and the changed arm is saved. */
    suspend fun reward(outcome: CardOutcome) = saving.withLock {
        // Locked, so two rewards for one arm are saved in the order they were counted.
        selector.reward(outcome.interventionId, outcome.variantId, outcome.helped)
        val arm = selector.export().arms
            .firstOrNull { it.interventionId == outcome.interventionId && it.variantId == outcome.variantId }
            ?: return@withLock
        repository.saveBanditArms(listOf(arm.toStored()))
    }

    private fun StoredArm.toEngine() =
        BanditArm(interventionId, variantId, alpha.roundToInt().coerceAtLeast(1), beta.roundToInt().coerceAtLeast(1))

    private fun BanditArm.toStored() = StoredArm(interventionId, variantId, alpha.toDouble(), beta.toDouble())
}
