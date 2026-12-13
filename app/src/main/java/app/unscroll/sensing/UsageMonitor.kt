package app.unscroll.sensing

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.Settings
import app.unscroll.data.local.SettingsStore
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.friction.FrictionInputs
import app.unscroll.engine.friction.OpenCounter
import app.unscroll.engine.friction.SessionTracker
import app.unscroll.engine.interventions.SessionContext
import app.unscroll.engine.model.AppClosed
import app.unscroll.engine.model.AppEvent
import app.unscroll.engine.model.AppOpened
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.plan.PlanSchedule
import app.unscroll.engine.time.Clock
import app.unscroll.engine.zones.DangerZones
import app.unscroll.engine.zones.ZoneKey
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The sensing logic behind `UsageMonitorService`: turns foreground changes of the target apps into opens and
 * sessions in Room, keeps the live [SessionContext], writes a `DailySummary` for each finished day and publishes
 * [events]. Every time it records comes from [clock] (the demo clock in demo mode). Calls are serialized.
 */
class UsageMonitor(
    private val repo: LocalRepository,
    private val settingsStore: SettingsStore,
    private val importer: UsageHistoryImporter,
    private val config: AppConfig,
    private val clock: Clock
) {
    private val _events = MutableSharedFlow<SensingEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Opened, Tick and Closed for the target apps. Hot: a late collector misses earlier events. */
    val events: SharedFlow<SensingEvent> = _events.asSharedFlow()

    private val mutex = Mutex()
    private val halfLife = Duration.ofMinutes(config.friction.opensHalfLifeMinutes.toLong())
    private val sessions = SessionTracker(config.session, clock)
    private val targetEvents = TargetEvents(config.targets.defaultPackages.toSet())
    private var installDate: LocalDate? = null
    private var today: LocalDate? = null
    private var opensToday: List<OpenEvent> = emptyList()
    private var zones: Set<ZoneKey> = emptySet()

    /** True while a target app is in front (the service then polls faster). Read without the lock: a hint only. */
    val inTarget: Boolean get() = targetEvents.openPackage != null

    /**
     * Closes sessions left running by a dead process, imports the usage history on the first run, catches up on
     * daily summaries, loads danger zones and picks up a target app that is already in front. Call it before the
     * other calls each time the service starts; repeating it is safe. The history is imported only once onboarding is
     * done (install date set), with the targets saved then.
     */
    suspend fun start() = locked {
        val settings = settingsStore.settings.first()
        applySettings(settings)
        if (targetEvents.openPackage == null) {
            withContext(Dispatchers.IO) {
                importer.closeOrphans()
                // Before onboarding saved the targets (a reboot mid-onboarding) the import waits for the next start.
                if (settings.installDate != null) importer.importIfFirstRun(settings.targetPackages)
            }
            // The monitor only starts while the app may work, so a locked period has ended.
            settingsStore.endLockedPeriod(clock.now().atZone(clock.zone).toLocalDate())
            rollOverIfNeeded()
            withContext(Dispatchers.IO) { importer.currentForeground() }?.let {
                handle(targetEvents.onResumes(listOf(it), clock.now()))
            }
        }
    }

    /** New target apps or install date (onboarding, settings). */
    suspend fun onSettings(settings: Settings) = locked { applySettings(settings) }

    /** One poll's new resume events. */
    suspend fun onResumes(events: List<ResumeEvent>) = locked {
        rollOverIfNeeded()
        handle(targetEvents.onResumes(events, clock.now()))
    }

    /** The screen turned off or the service is stopping: the open session ends now. */
    suspend fun onScreenOff() = locked { handle(targetEvents.onScreenOff(clock.now())) }

    /** Called on every poll. Rolls the day over and, while a target app is in front, emits a [SensingEvent.Tick]. */
    suspend fun tick() = locked {
        rollOverIfNeeded()
        targetEvents.openPackage?.let { _events.emit(SensingEvent.Tick(context(it))) }
    }

    /**
     * Serializes the calls, and finishes a state change even when the caller is cancelled (screen off cancels the
     * poll), so the in-memory state and Room never disagree.
     */
    private suspend fun <T> locked(block: suspend () -> T): T =
        withContext(NonCancellable) { mutex.withLock { block() } }

    private suspend fun applySettings(settings: Settings) {
        installDate = settings.installDate
        handle(targetEvents.setTargets(settings.targetPackages, clock.now()))
    }

    private suspend fun handle(appEvents: List<AppEvent>) {
        appEvents.forEach { event ->
            sessions.onEvent(event).forEach { repo.saveSession(it) }
            when (event) {
                is AppOpened -> {
                    val open = OpenEvent(event.pkg, event.at, OpenOutcome.IGNORED)
                    val id = repo.recordOpen(open)
                    opensToday = opensToday + open.copy(id = id)
                    _events.emit(SensingEvent.Opened(context(event.pkg), id))
                }
                is AppClosed -> _events.emit(SensingEvent.Closed(event.pkg, event.at))
            }
        }
    }

    private fun context(pkg: String): SessionContext {
        val now = clock.now()
        val date = now.atZone(clock.zone).toLocalDate()
        val inputs = FrictionInputs(
            sessionMinutes = sessions.sessionMinutes(),
            opensToday = OpenCounter.decayed(opensToday, now, halfLife),
            planWeek = PlanSchedule.week(installDate ?: date, date),
            inDangerZone = ZoneKey.of(pkg, now, clock.zone) in zones
        )
        return SessionContext(pkg, sessions.currentStart ?: now, inputs)
    }

    /** On a new local day: summaries for every finished day without one, fresh danger zones, today's opens. */
    private suspend fun rollOverIfNeeded() {
        val now = clock.now()
        val date = now.atZone(clock.zone).toLocalDate()
        if (date == today) return
        today = date

        // Every monitored day gets a summary, also one without target app use (the Today screen needs it).
        val earliest = listOfNotNull(
            repo.earliestSessionStart()?.atZone(clock.zone)?.toLocalDate(),
            installDate
        ).minOrNull()
        // Locked days get none: nothing was watched, which is not the same as no usage (ADR 0007).
        val unmonitored = settingsStore.settings.first().unmonitored
        val missing = DailySummaries.missingDays(repo.latestDailySummaryDate(), earliest, date)
        missing.filterNot { day -> unmonitored.any { day in it } }.forEach { day ->
            val (from, to) = dayStart(day) to dayStart(day.plusDays(1))
            repo.saveDailySummary(
                DailySummaries.build(day, repo.sessionsBetween(from, to), repo.opensBetween(from, to), clock.zone, now)
            )
        }

        val historyStart = dayStart(date.minusDays(config.zones.historyDays.toLong()))
        val todayStart = dayStart(date)
        zones = DangerZones.compute(
            repo.opensBetween(historyStart, todayStart),
            repo.sessionsBetween(historyStart, todayStart),
            config.zones,
            clock.zone
        )
        opensToday = repo.opensBetween(todayStart, dayStart(date.plusDays(1)))
    }

    private fun dayStart(date: LocalDate) = date.atStartOfDay(clock.zone).toInstant()

    private companion object {
        /** Implementation detail, not a tunable: a slow collector loses the oldest events, sensing never waits. */
        const val EVENT_BUFFER = 64
    }
}
