package app.unscroll.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.data.local.model.BanditArm
import app.unscroll.data.local.model.DailySummary
import app.unscroll.data.local.model.InterventionRating
import app.unscroll.data.local.model.InterventionShow
import app.unscroll.data.local.model.QuestProgress
import app.unscroll.data.local.model.SuggestionDone
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs the real Room queries against an in-memory database. */
@RunWith(RobolectricTestRunner::class)
class LocalRepositoryTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val day = LocalDate.of(2026, 12, 10)
    private val clock = FakeClock(at(10, 18), zone)
    private lateinit var db: UnscrollDatabase
    private lateinit var repo: LocalRepository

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

    @Test
    fun opensBetweenIsHalfOpenAndSorted() = runTest {
        repo.recordOpen(OpenEvent("a", at(10, 12), OpenOutcome.DISMISSED))
        repo.recordOpen(OpenEvent("a", at(10, 9), OpenOutcome.INTENTIONAL))
        repo.recordOpen(OpenEvent("a", at(10, 14), OpenOutcome.IGNORED))

        val opens = repo.opensBetween(at(10, 9), at(10, 14))

        assertEquals(listOf(at(10, 9), at(10, 12)), opens.map { it.at })
        assertEquals(OpenOutcome.INTENTIONAL, opens.first().outcome)
    }

    @Test
    fun setOpenOutcomeUpdatesTheSavedOpenWithoutAddingOne() = runTest {
        val id = repo.recordOpen(OpenEvent("a", at(10, 12), OpenOutcome.IGNORED))

        repo.setOpenOutcome(id, OpenOutcome.INTENTIONAL)

        assertEquals(
            listOf(OpenOutcome.INTENTIONAL),
            repo.opensBetween(at(10, 0), at(11, 0)).map { it.outcome }
        )
    }

    @Test
    fun saveSessionUpdatesTheOneWithTheSamePackageAndStart() = runTest {
        val id = repo.saveSession(Session("a", at(10, 9), null))
        val sameId = repo.saveSession(Session("a", at(10, 9), at(10, 9, 20)))
        repo.saveSession(Session("b", at(10, 9), null))

        val sessions = repo.sessionsBetween(at(10, 0), at(11, 0))

        assertEquals(id, sameId)
        assertEquals(listOf(Session("a", at(10, 9), at(10, 9, 20), id)), sessions.filter { it.pkg == "a" })
        assertEquals(2, sessions.size)
    }

    @Test
    fun sessionsBetweenIncludesOverlappingAndRunningSessions() = runTest {
        repo.saveSession(Session("a", at(9, 23, 50), at(10, 0, 10))) // crosses midnight
        repo.saveSession(Session("a", at(9, 20), at(9, 21))) // before
        repo.saveSession(Session("a", at(10, 17), null)) // running
        repo.saveSession(Session("a", at(11, 1), at(11, 2))) // after

        val starts = repo.sessionsBetween(at(10, 0), at(11, 0)).map { it.start }

        assertEquals(listOf(at(9, 23, 50), at(10, 17)), starts)
    }

    @Test
    fun dayUsageIsBuiltFromTheDaysSessions() = runTest {
        repo.saveSession(Session("a", at(9, 23, 50), at(10, 0, 10)))
        repo.saveSession(Session("b", at(10, 12), at(10, 12, 30)))
        repo.saveSession(Session("a", at(10, 17, 45), null)) // running, now is 18:00

        val usage = repo.dayUsage(day)

        assertEquals(mapOf("a" to 25, "b" to 30), usage.appMinutes)
        assertEquals(3, usage.activeIntervals.size)
    }

    @Test
    fun observeDayUsageEmitsWhenASessionIsSaved() = runTest {
        repo.observeDayUsage(day).test {
            assertEquals(emptyMap(), awaitItem().appMinutes)
            repo.saveSession(Session("a", at(10, 9), at(10, 9, 15)))
            assertEquals(mapOf("a" to 15), awaitItem().appMinutes)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun banditArmsAreUpsertedAndReadByIntervention() = runTest {
        repo.saveBanditArms(
            listOf(
                BanditArm(InterventionId.OPEN_PAUSE, "b", 1.0, 1.0),
                BanditArm(InterventionId.OPEN_PAUSE, "a", 1.0, 1.0),
                BanditArm(InterventionId.WIND_DOWN, "a", 1.0, 1.0)
            )
        )
        repo.saveBanditArms(listOf(BanditArm(InterventionId.OPEN_PAUSE, "a", 4.0, 2.0)))

        val arms = repo.banditArms(InterventionId.OPEN_PAUSE)

        assertEquals(
            listOf(
                BanditArm(InterventionId.OPEN_PAUSE, "a", 4.0, 2.0),
                BanditArm(InterventionId.OPEN_PAUSE, "b", 1.0, 1.0)
            ),
            arms
        )
        assertEquals(3, repo.allBanditArms().size)
    }

    @Test
    fun interventionShowCanBeRatedLater() = runTest {
        val id = repo.recordInterventionShow(InterventionShow(InterventionId.STOPPING_POINT, "v1", at(10, 9), false))
        repo.rateInterventionShow(id, InterventionRating.ANNOYING)

        val shows = repo.interventionShowsBetween(at(10, 0), at(11, 0))

        assertEquals(listOf(InterventionRating.ANNOYING), shows.map { it.rating })
    }

    @Test
    fun interventionShowCanBeMarkedDismissed() = runTest {
        val id = repo.recordInterventionShow(InterventionShow(InterventionId.WIND_DOWN, "v1", at(10, 9), false))
        repo.markInterventionShowDismissed(id)

        assertEquals(listOf(true), repo.interventionShowsBetween(at(10, 0), at(11, 0)).map { it.dismissed })
    }

    @Test
    fun dailySummaryIsUpsertedByDate() = runTest {
        repo.saveDailySummary(DailySummary(day, mapOf("a" to 10), 1, 4))
        repo.saveDailySummary(DailySummary(day, mapOf("a" to 12), 2, 5))

        assertEquals(DailySummary(day, mapOf("a" to 12), 2, 5), repo.dailySummary(day))
        repo.observeDailySummaries(day.minusDays(6), day).test {
            assertEquals(1, awaitItem().size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun questProgressAndSuggestionsAreObservable() = runTest {
        val week = LocalDate.of(2026, 12, 7)
        repo.saveQuestProgress(QuestProgress("walk", week, 1))
        repo.saveQuestProgress(QuestProgress("walk", week, 2))
        repo.recordSuggestionDone(SuggestionDone("stretch", at(10, 9)))

        repo.observeQuestProgress(week).test {
            assertEquals(listOf(QuestProgress("walk", week, 2)), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        repo.observeSuggestionsDoneBetween(at(10, 0), at(11, 0)).test {
            assertEquals(listOf("stretch"), awaitItem().map { it.suggestionId })
            cancelAndIgnoreRemainingEvents()
        }
    }
}
