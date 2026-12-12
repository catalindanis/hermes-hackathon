package app.unscroll.sensing

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.config.SessionConfig
import app.unscroll.engine.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.first

/**
 * Reads the usage history Android still keeps (about a week or more, depending on the phone) into Room, so danger
 * zones and progress work on the first day. [wallClock] must be the phone's real clock: usage events use it.
 */
class UsageHistoryImporter(
    private val source: UsageEventSource,
    private val repo: LocalRepository,
    private val settings: SettingsStore,
    private val sessionConfig: SessionConfig,
    private val wallClock: Clock
) {
    /** Imports once per install, for [targets]. Returns true when it imported now. */
    suspend fun importIfFirstRun(targets: Set<String>): Boolean {
        if (settings.settings.first().historyImported) return false
        val now = wallClock.now().toEpochMilli()
        // From 0: Android returns whatever it still keeps.
        val result = HistoryReplay.replay(source.query(0, now), targets, sessionConfig, endMillis = now)
        result.sessions.forEach { repo.saveSession(it) }
        repo.recordOpens(result.opens)
        settings.setHistoryImported(true)
        return true
    }

    /**
     * Ends sessions left running when the process died, at the first time their app left the front according to
     * the usage events, or at their start when the events show nothing. The end is never after now.
     */
    suspend fun closeOrphans() {
        val now = wallClock.now()
        repo.runningSessions().forEach { orphan ->
            val from = orphan.start.toEpochMilli()
            val exit = HistoryReplay.firstExitAfter(source.query(from, now.toEpochMilli()), orphan.pkg, from)
            val end = exit?.let(Instant::ofEpochMilli)?.coerceIn(orphan.start, maxOf(orphan.start, now))
            repo.saveSession(orphan.copy(end = end ?: orphan.start))
        }
    }
}
