package app.unscroll.access

import app.unscroll.data.local.Settings
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.access.Access
import app.unscroll.engine.access.AccessState
import app.unscroll.engine.config.AccessConfig
import app.unscroll.engine.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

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
    val state: Flow<AccessState> = combine(settings.settings, everyMinute()) { saved, _ -> stateOf(saved) }
        .distinctUntilChanged()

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
