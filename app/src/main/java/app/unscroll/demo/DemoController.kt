package app.unscroll.demo

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.time.DemoClock
import java.time.LocalDate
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
        mutex.withLock { start(installDate = { seeder.installDate(it) }, weeks = 1) }
    }

    /**
     * Like [enable], but with the plan in [week] and the history of the weeks before it, so week 1 has none.
     * It goes through [SettingsStore.startDemo], like every demo start.
     */
    suspend fun jumpToWeek(week: Int) {
        require(week >= 1) { "week must be 1 or more" }
        mutex.withLock { start(installDate = { seeder.installDate(it, week) }, weeks = week - 1) }
    }

    private suspend fun start(installDate: (LocalDate) -> LocalDate, weeks: Int) {
        val startedAt = clock.realNow()
        val today = startedAt.atZone(clock.zone).toLocalDate()
        // Saved before the clock changes, so a failed write leaves both as they were.
        settings.startDemo(startedAt, installDate(today))
        clock.start(startedAt)
        repository.clearHistory()
        seeder.seed(today, settings.settings.first().targetPackages, weeks)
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
