package app.unscroll.demo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.unscroll.access.AccessGate
import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.insights.Experiment
import app.unscroll.engine.insights.ImprovementRule
import app.unscroll.engine.insights.InsightCatalog
import app.unscroll.engine.insights.LongestScrollTimeRule
import app.unscroll.engine.insights.MostOpenedDayRule
import app.unscroll.engine.insights.WeekData
import app.unscroll.engine.insights.WeeklyReflection
import app.unscroll.engine.mandarin.MandarinGrowth
import app.unscroll.engine.mandarin.MandarinState
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.plan.PlanSchedule
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.time.DemoClock
import app.unscroll.engine.time.FakeClock
import app.unscroll.engine.zones.DangerZones
import app.unscroll.engine.zones.ZoneKey
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs the controller and the seeder against an in-memory database. */
@RunWith(RobolectricTestRunner::class)
class DemoControllerTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val today = LocalDate.of(2026, 12, 10)
    private val realNow: Instant = today.atTime(10, 0).atZone(zone).toInstant()
    private val real = FakeClock(realNow, zone)
    private val clock = DemoClock(real, timeScale = 60)
    private val config = AppConfig()
    private val instagram = "com.instagram.android"
    private val settings = SettingsStore(InMemoryDataStore(), config.targets.defaultPackages.toSet())
    private val realInstall = LocalDate.of(2026, 12, 9)
    private lateinit var db: UnscrollDatabase
    private lateinit var repo: LocalRepository
    private lateinit var controller: DemoController

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnscrollDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LocalRepository(db, clock)
        controller = DemoController(clock, settings, repo, DemoSeeder(repo, clock))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun sessions() = repo.sessionsBetween(Instant.EPOCH, realNow.plus(Duration.ofDays(30)))

    private suspend fun opens() = repo.opensBetween(Instant.EPOCH, realNow.plus(Duration.ofDays(30)))

    private suspend fun recordRealOpen() =
        repo.recordOpen(OpenEvent("real.app", realNow.minusSeconds(60), OpenOutcome.IGNORED))

    /** The stage the app would show now: good days since the install date, as the Today screen counts them. */
    private suspend fun mandarin(): MandarinState {
        val install = checkNotNull(settings.settings.first().installDate)
        val dates = generateSequence(install.minusDays(7)) { it.plusDays(1) }.takeWhile { it < today }.toList()
        val days = dates.mapNotNull { date ->
            repo.dailySummary(date)?.let { DayUsage(date, it.appMinutes, emptyList()) }
        }
        val good = ForgivingProgress(config.progress, clock)
            .goodDays(days, config.targets.defaultPackages.toSet(), install, today)
            .count { it.value }
        return MandarinGrowth.state(good, PlanSchedule.week(install, today), 0, config.mandarin)
    }

    @Test
    fun jumpingSetsTheWeekSeedsTheWeeksBeforeAndTheWeekBeforeInstall() = runTest {
        listOf(1, 3, 4, 5).forEach { week ->
            controller.jumpToWeek(week)

            val saved = settings.settings.first()
            val install = checkNotNull(saved.installDate)
            assertTrue(saved.demoMode)
            assertEquals(week, PlanSchedule.week(install, today))
            assertEquals(today.minusDays(7L * (week - 1)), install)
            val expectedDays = (1L..7L * week).map { today.minusDays(it) }.toSet()
            assertEquals(expectedDays, sessions().map { it.start.atZone(zone).toLocalDate() }.toSet(), "week $week")
        }
    }

    /** The numbers the demo script reads (vision, step 6): every day since install is a good one. */
    @Test
    fun theMandarinGrowsWithTheWeeksAndIsRipeAtWeekFour() = runTest {
        controller.jumpToWeek(1)
        assertEquals(MandarinState(0, 0, 3, null, grew = false, ripe = false), mandarin())

        controller.jumpToWeek(3)
        assertEquals(MandarinState(3, 14, 6, null, grew = true, ripe = false), mandarin())

        controller.jumpToWeek(4)
        assertEquals(MandarinState(4, 21, null, null, grew = true, ripe = true), mandarin())

        controller.jumpToWeek(5)
        assertEquals(MandarinState(4, 28, null, null, grew = true, ripe = true), mandarin())
    }

    @Test
    fun weekFourIsTheLastFreeWeekAndWeekFiveIsLockedWithoutPlusOrBonusDays() = runTest {
        val gate = AccessGate(settings, clock, real, config.access)

        controller.jumpToWeek(4)
        assertEquals(AccessState(true, AccessReason.FREE, 7), gate.state.first())

        controller.jumpToWeek(5)
        assertEquals(AccessState(false, AccessReason.LOCKED, 0), gate.state.first())
    }

    @Test
    fun anOlderHistoryKeepsTheLastWeekAndTheEveningDangerZone() = runTest {
        controller.enable()
        val lastWeek = (1L..7L).map { repo.dayUsage(today.minusDays(it)) }

        listOf(1, 3, 4, 5).forEach { week ->
            controller.jumpToWeek(week)

            assertEquals(lastWeek, (1L..7L).map { repo.dayUsage(today.minusDays(it)) }, "week $week")
            val zones = DangerZones.compute(opens(), sessions(), config.zones, zone)
            assertTrue(zones.all { it.hour in 18..19 }, "week $week: $zones")
            assertTrue(ZoneKey(today.dayOfWeek, 18, instagram) in zones, "week $week")
            assertTrue(ZoneKey(today.plusDays(1).dayOfWeek, 18, instagram) in zones, "week $week")
        }
    }

    private suspend fun reflection() = WeeklyReflection(
        config,
        clock,
        InsightCatalog(listOf(Experiment("water_first", textKey = "experiment_water_first")))
    )
        .build(
            (1L..14L).map {
                repo.dayUsage(today.minusDays(it))
            },
            sessions(),
            opens(),
            config.targets.defaultPackages.toSet()
        )
        .insights

    @Test
    fun theSampleDataReflectionNamesTheEveningScrollsAndTheMostOpenedDay() = runTest {
        controller.enable()

        assertEquals(setOf(LongestScrollTimeRule.ID, MostOpenedDayRule.ID), reflection().map { it.ruleId }.toSet())
    }

    /** After a jump the older weeks are heavier, so the drop since last week is the second insight. */
    @Test
    fun theReflectionStillLeadsWithTheEveningScrollsAfterAJump() = runTest {
        listOf(3, 4, 5).forEach { week ->
            controller.jumpToWeek(week)

            val insights = reflection()
            assertEquals(listOf(LongestScrollTimeRule.ID, ImprovementRule.ID), insights.map { it.ruleId }, "week $week")
            assertEquals(18, insights.first().args[LongestScrollTimeRule.ARG_HOUR], "week $week")
            assertEquals(47, insights.last().args[ImprovementRule.ARG_MINUTES_PER_DAY], "week $week")
        }
    }

    @Test
    fun disablingAfterAJumpRestoresTheRealInstallDate() = runTest {
        settings.setInstallDate(realInstall)
        controller.enable()
        controller.jumpToWeek(5)

        controller.disable()

        assertEquals(realInstall, settings.settings.first().installDate)
        assertTrue(sessions().isEmpty())
    }

    @Test
    fun loadingTheSampleDataAfterAJumpGivesWeekThreeAgain() = runTest {
        controller.jumpToWeek(5)

        controller.enable()

        assertEquals(3, PlanSchedule.week(checkNotNull(settings.settings.first().installDate), today))
        assertEquals(
            (1L..7L).map { today.minusDays(it) }.toSet(),
            sessions().map { it.start.atZone(zone).toLocalDate() }.toSet()
        )
    }

    @Test
    fun enablingSpeedsUpTheClockAndShowsWeekThree() = runTest {
        controller.enable()
        real.advance(Duration.ofSeconds(1))

        assertEquals(realNow.plus(Duration.ofMinutes(1)), clock.now())
        val saved = settings.settings.first()
        assertTrue(saved.demoMode)
        assertEquals(3, PlanSchedule.week(checkNotNull(saved.installDate), today))
    }

    @Test
    fun seedsSevenPastDaysWithIntentionalOpensAndCompletedSuggestions() = runTest {
        controller.enable()

        val pastWeek = (1L..7L).map { today.minusDays(it) }.toSet()
        assertEquals(pastWeek, sessions().map { it.start.atZone(zone).toLocalDate() }.toSet())
        assertTrue(sessions().all { checkNotNull(it.end) <= realNow })
        assertTrue(opens().any { it.outcome == OpenOutcome.INTENTIONAL })
        assertTrue(opens().any { it.outcome == OpenOutcome.DISMISSED })
        assertTrue(repo.observeSuggestionsDoneBetween(Instant.EPOCH, realNow).first().isNotEmpty())
        pastWeek.forEach { date ->
            val summary = checkNotNull(repo.dailySummary(date))
            assertEquals(repo.dayUsage(date).appMinutes, summary.appMinutes)
        }
    }

    @Test
    fun theEveningIsADangerZoneTodayAndTomorrow() = runTest {
        controller.enable()

        val zones = DangerZones.compute(opens(), sessions(), config.zones, zone)

        assertTrue(zones.all { it.hour in 18..19 })
        assertTrue(ZoneKey(today.dayOfWeek, 18, instagram) in zones)
        assertTrue(ZoneKey(today.plusDays(1).dayOfWeek, 18, instagram) in zones)
    }

    @Test
    fun theLongestScrollsStartAfterSix() = runTest {
        controller.enable()

        val rule = LongestScrollTimeRule(config.insights.minSessionsPerHour, config.insights.minExtraMinutes)
        val days = (1L..7L).map { repo.dayUsage(today.minusDays(it)) }
        val data = WeekData(days, emptyList(), sessions(), opens(), zone)

        assertEquals(18, rule.evaluate(data)?.args?.get(LongestScrollTimeRule.ARG_HOUR))
    }

    @Test
    fun reseedingReplacesTheDataAndRestartsTheClock() = runTest {
        controller.enable()
        val first = sessions().size
        real.advance(Duration.ofHours(1))

        controller.enable()

        assertEquals(first, sessions().size)
        assertEquals(real.now(), clock.now())
    }

    @Test
    fun seedsTheDefaultAppsWhenNoneArePicked() = runTest {
        settings.setTargetPackages(emptySet())

        controller.enable()

        assertEquals(config.targets.defaultPackages.toSet(), sessions().map { it.pkg }.toSet())
    }

    @Test
    fun enablingDeletesTheRealHistory() = runTest {
        recordRealOpen()

        controller.enable()

        assertFalse(opens().any { it.pkg == "real.app" })
    }

    @Test
    fun disablingRestoresTheRealClockAndInstallDateAndRemovesTheDemoData() = runTest {
        settings.setInstallDate(realInstall)
        controller.enable()
        real.advance(Duration.ofMinutes(1))

        controller.disable()

        assertEquals(real.now(), clock.now())
        val saved = settings.settings.first()
        assertFalse(saved.demoMode)
        assertNull(saved.demoStartedAt)
        assertEquals(realInstall, saved.installDate)
        assertTrue(sessions().isEmpty())
        assertTrue(opens().isEmpty())
    }

    @Test
    fun theAccessGateNeverReadsANewInstallDateWithTheOldClock() = runTest {
        val seen = mutableListOf<AccessReason>()
        val memory = InMemoryDataStore()
        lateinit var gate: AccessGate
        // Reads the gate right after every write, as a collector on another thread can.
        val watched = object : DataStore<Preferences> by memory {
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                memory.updateData(transform).also { seen += gate.state.first().reason }
        }
        val store = SettingsStore(watched, config.targets.defaultPackages.toSet())
        gate = AccessGate(store, clock, real, config.access)
        val demo = DemoController(clock, store, repo, DemoSeeder(repo, clock))
        store.setInstallDate(realInstall)

        demo.jumpToWeek(4)
        // 12 real hours are 30 demo days.
        real.advance(Duration.ofHours(12))
        demo.jumpToWeek(4)
        real.advance(Duration.ofHours(12))
        demo.disable()

        assertEquals(List(4) { AccessReason.FREE }, seen)
    }

    @Test
    fun disablingOutsideDemoModeKeepsTheHistory() = runTest {
        recordRealOpen()

        controller.disable()

        assertEquals(1, opens().size)
    }

    @Test
    fun demoTimeContinuesAfterARestart() = runTest {
        controller.enable()
        real.advance(Duration.ofMinutes(1))

        val restarted = DemoClock(real, timeScale = 60)
        DemoController(restarted, settings, repo, DemoSeeder(repo, restarted)).restore()

        assertEquals(clock.now(), restarted.now())
    }
}
