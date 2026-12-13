package app.unscroll.access

import app.unscroll.data.local.Settings
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.access.Access
import app.unscroll.engine.access.AccessState
import app.unscroll.engine.config.AccessConfig
import app.unscroll.engine.time.Clock
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Where the app asks whether it may work (ADR 0007). The rule itself is [Access.state]. The install date is compared
 * with [clock] (the demo clock in demo mode), the cached Plus end date with [wallClock].
 */
class AccessGate(
    private val settings: SettingsStore,
    private val clock: Clock,
    private val wallClock: Clock,
    private val config: AccessConfig
) {
    /** Emits on collection, then whenever the answer changes: after a settings write, or at the next minute check. */
    val state: Flow<AccessState> = combine(settings.settings, everyMinute()) { saved, _ -> saved to stateOf(saved) }
        .onEach { (saved, state) -> if (!state.allowed) remember(saved) }
        .map { (_, state) -> state }
        .distinctUntilChanged()

    /** Sensing needs to know which days were locked, so it doesn't record them as days without usage. */
    private suspend fun remember(saved: Settings) {
        val installDate = saved.installDate
        if (installDate == null || saved.lockedSince != null) return
        val plusEnd = saved.plusUntil?.atZone(clock.zone)?.toLocalDate()
        val since = Access.firstLockedDay(installDate, saved.bonusDays, plusEnd, config)
        try {
            settings.markLocked(since, installDate)
        } catch (e: IOException) {
            // The next minute tries again.
        }
    }

    private fun stateOf(saved: Settings): AccessState {
        val today = clock.now().atZone(clock.zone).toLocalDate()
        // No install date yet means onboarding isn't done: the free days haven't started.
        return Access.state(
            saved.installDate ?: today,
            today,
            saved.bonusDays,
            saved.plusUntil,
            wallClock.now(),
            config
        )
    }

    private fun everyMinute(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(1.minutes)
        }
    }
}
