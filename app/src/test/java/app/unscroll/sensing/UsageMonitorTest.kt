package app.unscroll.sensing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.FakeClock
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The sensing logic against a real in-memory Room database, a DataStore file and a fake usage event source. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UsageMonitorTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Bucharest")
    private val insta = "com.instagram.android"
    private val tiktok = "com.zhiliaoapp.musically"
    private val launcher = "com.android.launcher"
    private val config = AppConfig()
    private val clock = FakeClock(at(10, 12), zone)
    private lateinit var db: UnscrollDatabase
    private lateinit var repo: LocalRepository

    /** What the fake `UsageStatsManager` returns, and how often it was asked. */
    private var history: List<RawUsageEvent> = emptyList()
    private var queries = 0

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(zone).toInstant()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnscrollDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LocalRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    private fun TestScope.settings() = SettingsStore(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "settings.preferences_pb") },
        config.targets.defaultPackages.toSet()
    )

    private fun monitor(settings: SettingsStore): UsageMonitor {
        val source = UsageEventSource { from, to ->
            queries++
            history.filter { it.timeMillis in from until to }
        }
        return UsageMonitor(
            repo,
            settings,
            UsageHistoryImporter(source, repo, settings, config.session, clock),
            config,
            clock
        )
    }

    private fun TestScope.collect(monitor: UsageMonitor): List<SensingEvent> {
        val events = mutableListOf<SensingEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { monitor.events.collect { events += it } }
        return events
    }

    @Test
    fun recordsAnOpenAndItsSessionAndPublishesTheContext() = runTest {
        val store = settings()
        store.setInstallDate(LocalDate.of(2026, 12, 1)) // day 9 of the plan: week 2
        val monitor = monitor(store)
        monitor.start()
        val events = collect(monitor)

        monitor.onResumes(listOf(ResumeEvent(insta, 0)))
        clock.advance(Duration.ofMinutes(5))
        monitor.tick()
        monitor.onResumes(listOf(ResumeEvent(launcher, 0)))

        val opened = assertIs<SensingEvent.Opened>(events[0])
        assertEquals(insta, opened.context.pkg)
        assertEquals(at(10, 12), opened.context.sessionStart)
        assertEquals(2, opened.context.inputs.planWeek)
        assertEquals(1.0, opened.context.inputs.opensToday, 1e-9)
        val tick = assertIs<SensingEvent.Tick>(events[1])
        assertEquals(5.0, tick.context.inputs.sessionMinutes, 1e-9)
        assertEquals(SensingEvent.Closed(insta, at(10, 12, 5)), events[2])
        assertEquals(3, events.size)

        val open = repo.opensBetween(at(10, 0), at(11, 0)).single()
        assertEquals(opened.openId, open.id)
        assertEquals(OpenOutcome.IGNORED, open.outcome)
        assertEquals(at(10, 12), open.at)
        val session = repo.sessionsBetween(at(10, 0), at(11, 0)).single()
        assertEquals(Session(insta, at(10, 12), at(10, 12, 5), session.id), session)
    }

    @Test
    fun screenOffEndsTheSession() = runTest {
        val monitor = monitor(settings())
        monitor.start()
        monitor.onResumes(listOf(ResumeEvent(insta, 0)))
        assertTrue(monitor.inTarget)
        clock.advance(Duration.ofMinutes(2))

        monitor.onScreenOff()

        assertFalse(monitor.inTarget)
        assertEquals(at(10, 12, 2), repo.sessionsBetween(at(10, 0), at(11, 0)).single().end)
    }

    @Test
    fun followsTheTargetsFromSettings() = runTest {
        val store = settings()
        val monitor = monitor(store)
        monitor.start()
        monitor.onResumes(listOf(ResumeEvent(insta, 0)))

        store.setTargetPackages(setOf(tiktok))
        monitor.onSettings(store.settings.first())
        monitor.onResumes(listOf(ResumeEvent(launcher, 0), ResumeEvent(insta, 1)))

        assertFalse(monitor.inTarget)
        assertEquals(1, repo.opensBetween(at(10, 0), at(11, 0)).size)
        assertNotNull(repo.sessionsBetween(at(10, 0), at(11, 0)).single().end)
    }

    @Test
    fun startClosesOrphanedSessionsWhereTheirAppLeftTheFront() = runTest {
        val store = settings()
        store.setHistoryImported(true)
        repo.saveSession(Session(insta, at(10, 11), end = null))
        repo.saveSession(Session(tiktok, at(10, 11, 30), end = null))
        history =
            listOf(ResumeEvent(insta, at(10, 11, 1).toEpochMilli()), ScreenOffEvent(at(10, 11, 20).toEpochMilli()))

        monitor(store).start()

        assertEquals(emptyList(), repo.runningSessions())
        val sessions = repo.sessionsBetween(at(10, 0), at(11, 0)).associate { it.pkg to it.end }
        assertEquals(at(10, 11, 20), sessions[insta]) // first screen off after its start
        assertEquals(at(10, 12), sessions[tiktok]) // no exit found: it may still be in front, so it ends now
    }

    @Test
    fun firstRunImportsHistoryOnceAndSummarizesFinishedDays() = runTest {
        val store = settings()
        store.setInstallDate(LocalDate.of(2026, 12, 10))
        history = listOf(
            ResumeEvent(insta, at(8, 21).toEpochMilli()),
            ResumeEvent(launcher, at(8, 21, 30).toEpochMilli()),
            ResumeEvent(tiktok, at(9, 22).toEpochMilli()),
            ScreenOffEvent(at(9, 22, 10).toEpochMilli()),
            ResumeEvent("com.other", at(9, 23).toEpochMilli())
        )

        monitor(store).start()

        assertTrue(store.settings.first().historyImported)
        assertEquals(2, repo.opensBetween(at(8, 0), at(11, 0)).size)
        assertEquals(mapOf(insta to 30), repo.dailySummary(LocalDate.of(2026, 12, 8))?.appMinutes)
        val day9 = assertNotNull(repo.dailySummary(LocalDate.of(2026, 12, 9)))
        assertEquals(mapOf(tiktok to 10), day9.appMinutes)
        assertEquals(1, day9.totalOpens)
        assertEquals(null, repo.dailySummary(LocalDate.of(2026, 12, 10))) // today is not finished

        val queriesAfterImport = queries
        monitor(store).start()
        // Only the look-up of the app in front: no second import, and no orphans to look up.
        assertEquals(queriesAfterImport + 1, queries)
        assertEquals(2, repo.opensBetween(at(8, 0), at(11, 0)).size)
    }

    @Test
    fun dayRolloverWritesYesterdaysSummary() = runTest {
        clock.set(at(10, 23, 50))
        val store = settings()
        store.setHistoryImported(true)
        val monitor = monitor(store)
        monitor.start()
        monitor.onResumes(listOf(ResumeEvent(insta, 0)))

        clock.set(at(11, 0, 5))
        monitor.tick()

        val summary = assertNotNull(repo.dailySummary(LocalDate.of(2026, 12, 10)))
        assertEquals(mapOf(insta to 10), summary.appMinutes)
        assertEquals(1, summary.totalOpens)
        // The session keeps running across midnight.
        assertTrue(monitor.inTarget)
    }

    @Test
    fun historyWaitsForOnboarding() = runTest {
        val store = settings()
        history = listOf(ResumeEvent(insta, at(9, 21).toEpochMilli()), ScreenOffEvent(at(9, 21, 10).toEpochMilli()))

        monitor(store).start()

        assertFalse(store.settings.first().historyImported)
        assertEquals(emptyList(), repo.opensBetween(at(9, 0), at(10, 0)))
    }

    @Test
    fun startPicksUpATargetAlreadyInFront() = runTest {
        val store = settings()
        store.setHistoryImported(true)
        history = listOf(ResumeEvent(insta, at(10, 11, 40).toEpochMilli()))
        val monitor = monitor(store)
        val events = collect(monitor)

        monitor.start()

        assertTrue(monitor.inTarget)
        assertEquals(insta, assertIs<SensingEvent.Opened>(events.single()).context.pkg)
    }

    @Test
    fun aRepeatedImportAddsNoOpens() = runTest {
        val store = settings()
        history = listOf(ResumeEvent(insta, at(9, 21).toEpochMilli()), ScreenOffEvent(at(9, 21, 10).toEpochMilli()))
        val importer =
            UsageHistoryImporter({ from, to ->
                history.filter { it.timeMillis in from until to }
            }, repo, store, config.session, clock)

        importer.importIfFirstRun(setOf(insta))
        store.setHistoryImported(false) // as if the process died before the flag was written
        importer.importIfFirstRun(setOf(insta))

        assertEquals(1, repo.opensBetween(at(9, 0), at(10, 0)).size)
        assertEquals(1, repo.sessionsBetween(at(9, 0), at(10, 0)).size)
    }

    @Test
    fun daysWithoutUseSinceInstallGetAnEmptySummary() = runTest {
        val store = settings()
        store.setHistoryImported(true)
        store.setInstallDate(LocalDate.of(2026, 12, 8))

        monitor(store).start()

        assertEquals(0, repo.dailySummary(LocalDate.of(2026, 12, 8))?.totalOpens)
        assertEquals(emptyMap(), repo.dailySummary(LocalDate.of(2026, 12, 9))?.appMinutes)
        assertEquals(null, repo.dailySummary(LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun lockedDaysAreNotRecordedAsDaysWithoutUsage() = runTest {
        val store = settings()
        store.setHistoryImported(true)
        store.setInstallDate(LocalDate.of(2026, 12, 8))
        monitor(store).start()
        // Locked from day 12 until the app is opened again on day 20.
        store.markLocked(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 8))
        clock.advance(Duration.ofDays(10))
        val monitor = monitor(store)
        monitor.start()
        clock.advance(Duration.ofDays(2))
        monitor.tick()

        val recorded = (8..21).filter { repo.dailySummary(LocalDate.of(2026, 12, it)) != null }
        assertEquals(listOf(8, 9, 10, 11, 21), recorded)
    }

    @Test
    fun aRegularHourBecomesADangerZone() = runTest {
        val store = settings()
        store.setHistoryImported(true)
        // One week before, at the same weekday and hour, is the heaviest bucket.
        repo.saveSession(Session(insta, at(3, 12), at(3, 12, 40)))
        repo.saveSession(Session(insta, at(4, 9), at(4, 9, 5)))
        val monitor = monitor(store)
        monitor.start()
        val events = collect(monitor)

        monitor.onResumes(listOf(ResumeEvent(insta, 0)))

        assertTrue(assertIs<SensingEvent.Opened>(events.single()).context.inputs.inDangerZone)
    }
}
