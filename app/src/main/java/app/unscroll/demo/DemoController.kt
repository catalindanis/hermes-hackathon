package app.unscroll.demo

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.time.DemoClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Turns demo mode on and off. Both directions delete the local usage history. */
class DemoController(
    private val clock: DemoClock,
    private val settings: SettingsStore,
    private val repository: LocalRepository,
    private val seeder: DemoSeeder
) {
    private val mutex = Mutex()

    /** Starts the fast clock now and replaces the history with a seeded week. Calling it again reseeds. */
    suspend fun enable() {
        mutex.withLock {
            val startedAt = clock.realNow()
            val today = startedAt.atZone(clock.zone).toLocalDate()
            // Saved before the clock changes, so a failed write leaves both as they were.
            settings.startDemo(startedAt, seeder.installDate(today))
            clock.start(startedAt)
            repository.clearHistory()
            seeder.seed(today, settings.settings.first().targetPackages)
        }
    }

    /** Removes the demo data and goes back to the real clock and the real install date. */
    suspend fun disable() {
        mutex.withLock {
            // Without this check, a second call would delete real history.
            if (!settings.settings.first().demoMode) return
            repository.clearHistory()
            settings.stopDemo()
            clock.stop()
        }
    }

    /** Continues demo time after the process was restarted. Call once at app start. */
    suspend fun restore() {
        mutex.withLock {
            settings.settings.first().demoStartedAt?.let { clock.start(it) }
        }
    }
}
