package app.unscroll.sync

import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.engine.catalog.AppCategory
import app.unscroll.engine.catalog.CategoryCatalog
import app.unscroll.engine.config.ProgressConfig
import app.unscroll.engine.goals.GoalMetricRegistry
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

private const val INSTAGRAM = "com.instagram.android"
private const val GROUP = "group-1"

// 2026-12-16 is a Wednesday: the week before it started on Monday 7 December.
private val TODAY = LocalDate.of(2026, 12, 16)
private val LAST_WEEK = LocalDate.of(2026, 12, 7)
private val WEEK_BEFORE = LocalDate.of(2026, 11, 30)

class GoalEvaluatorTest {
    private val clock = FakeClock(Instant.parse("2026-12-16T10:00:00Z"))
    private val remote = FakeGoalSyncRemote()
    private val usage = FakeGoalUsageSource()
    private val settings = SettingsStore(InMemoryDataStore(), defaultTargets = setOf(INSTAGRAM))
    private val logs = mutableListOf<String>()

    private val evaluator = GoalEvaluator(
        remote = remote,
        usage = usage,
        settings = settings,
        metrics = GoalMetricRegistry.create(
            CategoryCatalog(listOf(AppCategory("social", listOf(INSTAGRAM)))),
            clock
        ),
        progress = ForgivingProgress(ProgressConfig(), clock),
        clock = clock,
        log = { logs += it }
    )

    private fun day(date: LocalDate, minutes: Int) = DayUsage(date, mapOf(INSTAGRAM to minutes), emptyList())

    private fun maxMinutes(max: Int): JsonObject = buildJsonObject {
        put("package", INSTAGRAM)
        put("maxMinutes", max)
    }

    private fun goal(
        id: String = "goal-1",
        start: LocalDate = LocalDate.of(2026, 12, 14),
        durationDays: Int = 7,
        metricType: String? = "app_max_minutes",
        params: JsonObject = maxMinutes(30)
    ) = Goal(
        id = id,
        groupId = GROUP,
        templateId = "template",
        metricType = metricType,
        params = params,
        startDate = start,
        durationDays = durationDays,
        requiredDays = 5,
        successRule = "all_members_same_day",
        status = GoalStatus.ACTIVE
    )

    private fun sentDays() = remote.daily.map { it.day }

    /** 50 minutes a day in the week before last and 20 a day last week: 210 minutes gained, 7 half-hours. */
    private fun twoWeeks(): List<DayUsage> =
        (0L..6L).map { day(WEEK_BEFORE.plusDays(it), 50) } + (0L..6L).map { day(LAST_WEEK.plusDays(it), 20) }

    @Test
    fun sendsEveryFinishedDayWithItsResult() = runTest {
        remote.goals = listOf(goal())
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20), day(LocalDate.of(2026, 12, 15), 45))

        val report = evaluator.run()

        assertEquals(
            listOf(
                Daily("goal-1", LocalDate.of(2026, 12, 14), met = true, showName = true),
                Daily("goal-1", LocalDate.of(2026, 12, 15), met = false, showName = true)
            ),
            remote.daily
        )
        assertEquals(2, report.resultsSent)
        assertNull(report.error)
    }

    @Test
    fun doesNotSendADayTwice() = runTest {
        remote.goals = listOf(goal())
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20), day(LocalDate.of(2026, 12, 15), 45))
        evaluator.run()

        val second = evaluator.run()

        assertEquals(2, remote.daily.size)
        assertEquals(0, second.resultsSent)
        assertEquals(2, settings.settings.first().submittedResults.size)
    }

    @Test
    fun catchesUpOnMissedDaysAndStopsAfterTheLastDayOfTheGoal() = runTest {
        // The window is 10 to 12 December. The goal is still "active" on the server on the 16th.
        remote.goals = listOf(goal(start = LocalDate.of(2026, 12, 10), durationDays = 3))
        usage.days = (8L..14L).map { day(LocalDate.of(2026, 12, 1).plusDays(it), 10) }

        evaluator.run()

        assertEquals(
            listOf(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 12)),
            sentDays()
        )
    }

    @Test
    fun doesNotSendTodayBecauseItIsNotOver() = runTest {
        remote.goals = listOf(goal(start = LocalDate.of(2026, 12, 15)))
        usage.days = listOf(day(LocalDate.of(2026, 12, 15), 5), day(TODAY, 5))

        evaluator.run()

        assertEquals(listOf(LocalDate.of(2026, 12, 15)), sentDays())
    }

    @Test
    fun hidesTheNameOnlyOnTheDayThePersonChose() = runTest {
        remote.goals = listOf(goal())
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20), day(LocalDate.of(2026, 12, 15), 20))
        settings.setHiddenNameDay(LocalDate.of(2026, 12, 15))

        evaluator.run()

        assertEquals(listOf(true, false), remote.daily.map { it.showName })
    }

    @Test
    fun skipsADayWithoutDataAndSendsItOnceTheDataIsThere() = runTest {
        remote.goals = listOf(goal())
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20))

        evaluator.run()
        assertEquals(listOf(LocalDate.of(2026, 12, 14)), sentDays())

        usage.days += day(LocalDate.of(2026, 12, 15), 20)
        evaluator.run()

        assertEquals(listOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 15)), sentDays())
    }

    @Test
    fun evaluatesTodayOnRequestAndDoesNotRememberIt() = runTest {
        remote.goals = listOf(goal(start = LocalDate.of(2026, 12, 15)))
        usage.days = listOf(day(LocalDate.of(2026, 12, 15), 20))

        val first = evaluator.run(includeToday = true)
        val second = evaluator.run(includeToday = true)

        // Today has no sessions yet: no time in the app, so the goal is met.
        assertEquals(listOf(LocalDate.of(2026, 12, 15), TODAY, TODAY), sentDays())
        assertEquals(listOf(true, true, true), remote.daily.map { it.met })
        assertEquals(2, first.resultsSent)
        assertEquals(1, second.resultsSent)
        assertEquals(1, settings.settings.first().submittedResults.size)
    }

    @Test
    fun skipsGoalsItCannotEvaluateAndKeepsGoingWithTheRest() = runTest {
        remote.goals = listOf(
            goal(id = "template-off", metricType = null),
            goal(id = "newer-template", metricType = "teleport"),
            goal(id = "bad-params", params = buildJsonObject { put("package", INSTAGRAM) }),
            goal(id = "good")
        )
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20))

        val report = evaluator.run()

        assertEquals(listOf("good"), remote.daily.map { it.goalId })
        assertEquals(3, report.skippedGoals)
        assertNull(report.error)
        // Only the metric type is logged, never a package name or a minute count.
        assertTrue(logs.isNotEmpty() && logs.none { INSTAGRAM in it })
    }

    @Test
    fun judgesADayAgainstTheDaysBeforeIt() = runTest {
        val improve = buildJsonObject {
            put("category", "social")
            put("weeklyMinutes", 70)
        }
        remote.goals = listOf(goal(metricType = "improve_vs_last_week", params = improve))
        usage.days = (0L..6L).map { day(LAST_WEEK.plusDays(it), 60) } +
            day(LocalDate.of(2026, 12, 14), 40) +
            day(LocalDate.of(2026, 12, 15), 55)

        evaluator.run()

        // 14 Dec: 40 is at most 60 - 10. 15 Dec: 55 is more than the average of the week before (about 47).
        assertEquals(listOf(true, false), remote.daily.map { it.met })
    }

    @Test
    fun stopsAtTheFirstServerFailureAndKeepsWhatWasSent() = runTest {
        remote.goals = listOf(goal())
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20), day(LocalDate.of(2026, 12, 15), 20))
        remote.failDailyCall = 2

        val report = evaluator.run()

        assertEquals(RemoteError.Kind.NETWORK, report.error?.kind)
        assertEquals(1, report.resultsSent)
        assertEquals(1, settings.settings.first().submittedResults.size)
        assertTrue(remote.gains.isEmpty() && remote.recaps.isEmpty())

        remote.failDailyCall = null
        remote.daily.clear()
        evaluator.run()

        assertEquals(listOf(LocalDate.of(2026, 12, 15)), sentDays())
    }

    @Test
    fun reportsAFailureToListTheGoals() = runTest {
        remote.goalsFailure = RemoteError(RemoteError.Kind.OFFLINE)

        val report = evaluator.run()

        assertEquals(RemoteError.Kind.OFFLINE, report.error?.kind)
        assertTrue(remote.daily.isEmpty() && remote.recaps.isEmpty())
    }

    @Test
    fun forgetsTheDaysOfGoalsThatAreNoLongerActive() = runTest {
        remote.goals = listOf(goal())
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20))
        evaluator.run()

        remote.goals = emptyList()
        evaluator.run()

        assertTrue(settings.settings.first().submittedResults.isEmpty())
    }

    @Test
    fun twoRunsAtOnceSendEachDayOnce() = runTest {
        remote.goals = listOf(goal())
        remote.pauseMs = 5
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 20), day(LocalDate.of(2026, 12, 15), 20))

        listOf(async { evaluator.run() }, async { evaluator.run() }).forEach { it.await() }

        assertEquals(2, remote.daily.size)
    }

    @Test
    fun sendsTheWeeklyGainThenAsksForTheRecapOncePerGroupAndWeek() = runTest {
        remote.groups = listOf("group-1", "group-2")
        usage.days = twoWeeks()

        val report = evaluator.run()

        assertEquals(listOf(Gain("group-1", LAST_WEEK, 7), Gain("group-2", LAST_WEEK, 7)), remote.gains)
        assertEquals(listOf("group-1" to LAST_WEEK, "group-2" to LAST_WEEK), remote.recaps)
        assertEquals(2, report.gainsSent)

        evaluator.run()

        assertEquals(2, remote.gains.size)
        assertEquals(2, remote.recaps.size)
    }

    @Test
    fun sendsNoGainWithTooLittleDataButStillAsksForTheRecapOnce() = runTest {
        remote.groups = listOf("group-1")

        val report = evaluator.run()
        evaluator.run()

        assertTrue(remote.gains.isEmpty())
        assertEquals(listOf("group-1" to LAST_WEEK), remote.recaps)
        assertEquals(0, report.gainsSent)
        assertNull(report.error)
    }

    @Test
    fun aFailedGainIsTriedAgainAndTheRecapWaitsForIt() = runTest {
        remote.groups = listOf("group-1")
        usage.days = twoWeeks()
        remote.failGain = true

        val failed = evaluator.run()

        assertEquals(RemoteError.Kind.NETWORK, failed.error?.kind)
        assertTrue(remote.recaps.isEmpty())

        remote.failGain = false
        evaluator.run()

        assertEquals(listOf(Gain("group-1", LAST_WEEK, 7)), remote.gains)
        assertEquals(listOf("group-1" to LAST_WEEK), remote.recaps)
    }

    @Test
    fun aFailedRecapCallIsTriedAgain() = runTest {
        remote.groups = listOf("group-1")
        remote.failRecap = true

        val failed = evaluator.run()
        remote.failRecap = false
        evaluator.run()
        evaluator.run()

        assertEquals(RemoteError.Kind.NETWORK, failed.error?.kind)
        assertEquals(listOf("group-1" to LAST_WEEK), remote.recaps)
    }

    @Test
    fun theRecapIsAskedForAgainUntilTheServerIsReady() = runTest {
        remote.groups = listOf("group-1")
        usage.days = twoWeeks()
        remote.recapReady = false

        evaluator.run()
        evaluator.run()
        remote.recapReady = true
        evaluator.run()
        evaluator.run()

        // The gain is an upsert, so it goes again with each ask; once the recap exists, nothing more is sent.
        assertEquals(3, remote.recaps.size)
        assertEquals(3, remote.gains.size)
    }

    @Test
    fun aRefusedGoalDoesNotStopTheOtherGoalsOrTheWeeklyGain() = runTest {
        remote.goals = listOf(goal(id = "refused"), goal(id = "fine"))
        remote.groups = listOf("group-1")
        remote.refuseGoal = "refused"
        usage.days = twoWeeks() + day(LocalDate.of(2026, 12, 14), 20)

        val report = evaluator.run()

        assertEquals(listOf("fine"), remote.daily.map { it.goalId })
        assertEquals(1, report.failedGoals)
        assertNull(report.error)
        assertEquals(listOf(Gain("group-1", LAST_WEEK, 7)), remote.gains)
    }

    @Test
    fun remembersNothingInDemoMode() = runTest {
        settings.startDemo(Instant.EPOCH, LocalDate.of(2026, 12, 1))
        remote.goals = listOf(goal())
        remote.groups = listOf("group-1")
        usage.days = twoWeeks() + day(LocalDate.of(2026, 12, 14), 20)

        evaluator.run()
        evaluator.run()

        // Sent again each time (the server keeps a met day), but never marked as done.
        assertEquals(2, remote.daily.size)
        assertEquals(2, remote.recaps.size)
        assertTrue(settings.settings.first().submittedResults.isEmpty())
        assertTrue(settings.settings.first().submittedGains.isEmpty())
    }

    @Test
    fun nothingSentToTheServerNamesAnAppOrACount() = runTest {
        remote.goals = listOf(goal(params = maxMinutes(31)))
        remote.groups = listOf("group-1")
        usage.days = listOf(day(LocalDate.of(2026, 12, 14), 29)) +
            (0L..6L).map { day(WEEK_BEFORE.plusDays(it), 53) } +
            (0L..6L).map { day(LAST_WEEK.plusDays(it), 29) }

        evaluator.run()

        // Every argument that was sent: ids, a day, met, show_name, and the rounded half-hours.
        assertEquals(
            listOf(
                "goal-1 2026-12-14 true true",
                "group-1 2026-12-07 6",
                "group-1 2026-12-07"
            ),
            remote.everything
        )
    }
}
