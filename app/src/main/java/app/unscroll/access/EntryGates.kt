package app.unscroll.access

import app.unscroll.engine.access.AccessState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

// How each entry point outside the screens follows the gate (ADR 0007), kept apart from the Android classes so the
// rules can be tested. Pass them `AccessGate.state`.

/** The boot receiver: starts the monitor only with usage access and an open gate. */
suspend fun startAfterBoot(access: Flow<AccessState>, hasUsageAccess: Boolean, start: () -> Unit) {
    if (hasUsageAccess && access.first().allowed) start()
}

/** Background work: runs [work] with an open gate, otherwise returns [locked]. */
suspend fun <T> whileAllowed(access: Flow<AccessState>, locked: T, work: suspend () -> T): T =
    if (access.first().allowed) work() else locked

/**
 * The monitor service: [run] only when the gate is open at the start, then [lock] as soon as it is locked, which is
 * at once if it already was. Suspends until then.
 */
suspend fun runUntilLocked(access: Flow<AccessState>, run: () -> Unit, lock: suspend () -> Unit) {
    if (access.first().allowed) {
        run()
        access.first { !it.allowed }
    }
    lock()
}
