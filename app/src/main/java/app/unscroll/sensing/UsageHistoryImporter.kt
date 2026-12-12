package app.unscroll.sensing

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.config.SessionConfig
import app.unscroll.engine.time.Clock
import java.time.Duration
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
    /**
     * Imports once per install, for [targets]. Returns true when it imported now. The data is saved in one
     * transaction and a repeated import skips opens already saved, so dying before the flag is written is harmless.
     */
    suspend fun importIfFirstRun(targets: Set<String>): Boolean {
        if (settings.settings.first().historyImported) return false
        val now = wallClock.now().toEpochMilli()
        // From 0: Android returns whatever it still keeps.
        val result = HistoryReplay.replay(source.query(0, now), targets, sessionConfig, endMillis = now)
        repo.saveHistory(result.sessions, result.opens)
        settings.setHistoryImported(true)
        return true
    }

    /**
     * Ends sessions left running when the process died, at the first time their app left the front according to
     * the usage events. With no exit found the app may still be in front, so the session ends now (live sensing
     * then opens a new one). The end is never before the start.
     */
    suspend fun closeOrphans() {
        val now = wallClock.now()
        repo.runningSessions().forEach { orphan ->
            // A start ahead of the wall clock (demo clock) has no events to read.
            val from = minOf(orphan.start, now).toEpochMilli()
            val exit = HistoryReplay.firstExitAfter(source.query(from, now.toEpochMilli()), orphan.pkg, from)
            val end = exit?.let(Instant::ofEpochMilli) ?: now
            repo.saveSession(orphan.copy(end = maxOf(end, orphan.start)))
        }
    }

    /**
     * The app in front now, from the newest resume in the last day, so a restart while a target is open picks it
     * up at once instead of waiting for the next resume. Null when the screen turned off after it.
     */
    fun currentForeground(): ResumeEvent? {
        val now = wallClock.now()
        val events = source.query(now.minus(FOREGROUND_LOOKBACK).toEpochMilli(), now.toEpochMilli())
        return events.maxByOrNull { it.timeMillis } as? ResumeEvent
    }

    private companion object {
        /** Implementation detail: how far back a restart looks for the app in front. */
        val FOREGROUND_LOOKBACK: Duration = Duration.ofDays(1)
    }
}
