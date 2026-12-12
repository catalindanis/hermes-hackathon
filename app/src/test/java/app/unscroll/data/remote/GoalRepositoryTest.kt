package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.data.remote.model.GoalStatus
import io.ktor.http.HttpMethod
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

class GoalRepositoryTest {
    private val groupId = "aaaaaaaa-0000-4000-8000-000000000001"
    private val goalId = "bbbbbbbb-0000-4000-8000-000000000002"
    private val monday = LocalDate.of(2026, 12, 7)

    private val goalJson =
        """{"id":"$goalId","group_id":"$groupId","template_id":"instagram_max_1h",
            "params":{"package":"com.instagram.android","maxMinutes":45},"start_date":"2026-12-12",
            "duration_days":7,"required_days":5,"success_rule":"all_members_same_day","status":"active"}"""

    /** `start_goal` returns the bare goal row; the template lookup that follows returns its metric. */
    private fun io.ktor.client.engine.mock.MockRequestHandleScope.startGoalAnswer(path: String) =
        if (path.endsWith("/goal_templates")) json("""[{"metric_type":"app_max_minutes"}]""") else json(goalJson)

    private fun repository(remote: Remote) = GoalRepository(remote.provider, remote.auth)

    private fun errorKind(result: Result<*>): RemoteError.Kind = (result.exceptionOrNull() as RemoteError).kind

    @Test
    fun activeAndReachedGoalsReadsBothStatusesOfTheGroup() = runTest {
        val remote = Remote { json("[$goalJson]") }

        val goals = repository(remote).activeAndReachedGoals(groupId).getOrThrow()

        assertEquals(goalId, goals.single().id)
        val call = remote.backend.restCalls().single()
        assertTrue(call.query.contains("group_id=eq.$groupId"), "query=${call.query}")
        assertTrue(call.query.contains("active") && call.query.contains("succeeded"), "query=${call.query}")
    }

    @Test
    fun goalProgressTakesTheHighestCountOfEachGoalFromTheFeed() = runTest {
        val remote = Remote {
            json(
                """[{"payload":{"goalId":"$goalId","templateId":"instagram_max_1h","daysDone":3,"daysNeeded":5}},
                    {"payload":{"goalId":"$goalId","daysDone":1}},
                    {"payload":{"goalId":"other","daysDone":2}},
                    {"payload":{"templateId":"no_goal_id"}}]"""
            )
        }

        val progress = repository(remote).goalProgress(groupId).getOrThrow()

        assertEquals(mapOf(goalId to 3, "other" to 2), progress)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/feed_events", call.path)
        assertTrue(call.query.contains("group_id=eq.$groupId"), "query=${call.query}")
        assertTrue(
            call.query.contains("group_progress") && call.query.contains("goal_completed"),
            "query=${call.query}"
        )
    }

    @Test
    fun templatesReadsTheActiveOnesInIdOrder() = runTest {
        val remote = Remote {
            json(
                """[{"id":"no_phone_after_11pm","metric_type":"curfew","params":{"from":"23:00","to":"05:00"},
                    "title_key":"goal_title_no_phone_after_11pm","default_duration_days":7,"default_required_days":5,
                    "success_rule":"all_members_same_day","active":true}]"""
            )
        }

        val templates = repository(remote).templates().getOrThrow()

        val template = templates.single()
        assertEquals("no_phone_after_11pm", template.id)
        assertEquals("curfew", template.metricType)
        assertEquals(JsonPrimitive("23:00"), template.params["from"])
        assertEquals("goal_title_no_phone_after_11pm", template.titleKey)
        assertEquals(7 to 5, template.defaultDurationDays to template.defaultRequiredDays)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/goal_templates", call.path)
        assertTrue(call.query.contains("active=eq.true") && call.query.contains("order=id.asc"), "query=${call.query}")
    }

    @Test
    fun startGoalSendsOnlyWhatWasChosen() = runTest {
        val remote = Remote { request -> startGoalAnswer(request.url.encodedPath) }

        val goal = repository(remote).startGoal(groupId, "instagram_max_1h").getOrThrow()

        assertEquals(goalId, goal.id)
        assertEquals(GoalStatus.ACTIVE, goal.status)
        // The RPC returns the bare row, so the repository looks the metric up: the goal is ready to evaluate.
        assertEquals("app_max_minutes", goal.metricType)
        assertEquals(LocalDate.of(2026, 12, 18), goal.lastDay)
        assertEquals(JsonPrimitive(45), goal.params["maxMinutes"])
        val call = remote.backend.callsTo("/rpc/start_goal").single()
        assertEquals("/rest/v1/rpc/start_goal", call.path)
        assertEquals(
            JsonObject(
                mapOf(
                    "group_id" to JsonPrimitive(groupId),
                    "template_id" to JsonPrimitive("instagram_max_1h"),
                    "params" to JsonNull,
                    "duration" to JsonNull,
                    "required" to JsonNull
                )
            ),
            call.bodyJson()
        )
    }

    @Test
    fun startGoalCanOverrideNumbers() = runTest {
        val remote = Remote { request -> startGoalAnswer(request.url.encodedPath) }
        val overrides = mapOf("maxMinutes" to 45)

        repository(remote).startGoal(groupId, "instagram_max_1h", overrides, durationDays = 14, requiredDays = 10)

        val body = remote.backend.callsTo("/rpc/start_goal").single().bodyJson()
        assertEquals(buildJsonObject { put("maxMinutes", 45) }, body["params"])
        assertEquals(JsonPrimitive(14), body["duration"])
        assertEquals(JsonPrimitive(10), body["required"])
    }

    @Test
    fun startGoalMapsItsErrors() = runTest {
        assertEquals(
            RemoteError.Kind.TOO_MANY_GOALS,
            errorKind(repository(Remote { rpcError("too_many_goals") }).startGoal(groupId, "x"))
        )
        for (code in listOf("invalid_template", "invalid_params", "invalid_duration", "invalid_required")) {
            assertEquals(
                RemoteError.Kind.INVALID_GOAL,
                errorKind(repository(Remote { rpcError(code) }).startGoal(groupId, "x")),
                code
            )
        }
        assertEquals(
            RemoteError.Kind.NOT_MEMBER,
            errorKind(repository(Remote { rpcError("not_member") }).startGoal(groupId, "x"))
        )
    }

    @Test
    fun activeGoalsReadsActiveRowsWithTheirMetricType() = runTest {
        val remote = Remote {
            json("[${goalJson.dropLast(1)},\"goal_templates\":{\"metric_type\":\"app_max_minutes\"}}]")
        }

        val goal = repository(remote).activeGoals().getOrThrow().single()

        assertEquals("app_max_minutes", goal.metricType)
        assertEquals(LocalDate.of(2026, 12, 12), goal.startDate)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/group_goals", call.path)
        assertTrue(call.query.contains("status=eq.active"), "query=${call.query}")
        assertTrue(call.query.contains("goal_templates"), "query=${call.query}")
        assertTrue(!call.query.contains("group_id=eq."), "query=${call.query}")
    }

    @Test
    fun activeGoalsCanBeLimitedToOneGroupAndKeepsGoalsWithoutATemplate() = runTest {
        val remote = Remote { json("[$goalJson]") }

        val goal = repository(remote).activeGoals(groupId).getOrThrow().single()

        assertNull(goal.metricType)
        assertTrue(remote.backend.restCalls().single().query.contains("group_id=eq.$groupId"))
    }

    @Test
    fun submitDailyResultUpsertsOnlyTheBooleanForTheOwnRow() = runTest {
        val remote = Remote()

        val result = repository(
            remote
        ).submitDailyResult(goalId, LocalDate.of(2026, 12, 13), met = true, showName = false)

        assertEquals(Result.success(Unit), result)
        val call = remote.backend.restCalls().single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals("/rest/v1/daily_results", call.path)
        assertTrue(call.prefer.orEmpty().contains("resolution=merge-duplicates"), "prefer=${call.prefer}")
        assertEquals(
            JsonObject(
                mapOf(
                    "goal_id" to JsonPrimitive(goalId),
                    "user_id" to JsonPrimitive(MockSupabase.USER_ID),
                    "day" to JsonPrimitive("2026-12-13"),
                    "met" to JsonPrimitive(true),
                    "show_name" to JsonPrimitive(false)
                )
            ),
            call.bodyJson()
        )
    }

    @Test
    fun submitDailyResultFailuresAreMapped() = runTest {
        val outsideWindow = Remote { rpcError("invalid_day") }
        // The guard trigger's invalid_day is a bug in the caller, not something to show: it stays a server error.
        assertEquals(
            RemoteError.Kind.SERVER,
            errorKind(repository(outsideWindow).submitDailyResult(goalId, monday, met = true, showName = true))
        )
    }

    @Test
    fun submitWeeklyGainSendsRoundedHalfHours() = runTest {
        val remote = Remote()

        assertEquals(Result.success(Unit), repository(remote).submitWeeklyGain(groupId, monday, 9))

        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/submit_weekly_gain", call.path)
        assertEquals(
            JsonObject(
                mapOf(
                    "group_id" to JsonPrimitive(groupId),
                    "week_start" to JsonPrimitive("2026-12-07"),
                    "half_hours" to JsonPrimitive(9)
                )
            ),
            call.bodyJson()
        )
    }

    @Test
    fun groupWeeklyGainIsANumberOrNullUntilTheRecap() = runTest {
        assertEquals(Result.success(9), repository(Remote { json("9") }).groupWeeklyGain(groupId, monday))
        val pending = Remote { json("null") }
        assertEquals(Result.success(null), repository(pending).groupWeeklyGain(groupId, monday))
        assertEquals("/rest/v1/rpc/group_weekly_gain", pending.backend.restCalls().single().path)
    }

    @Test
    fun postWeeklyRecapReturnsWhetherItExists() = runTest {
        assertEquals(Result.success(true), repository(Remote { json("true") }).postWeeklyRecap(groupId, monday))
        val early = Remote { json("false") }
        assertEquals(Result.success(false), repository(early).postWeeklyRecap(groupId, monday))
        assertEquals("/rest/v1/rpc/post_weekly_recap", early.backend.restCalls().single().path)
        assertEquals(
            RemoteError.Kind.NOT_MEMBER,
            errorKind(repository(Remote { rpcError("not_member") }).postWeeklyRecap(groupId, monday))
        )
    }

    @Test
    fun offlineRepositoryFailsWithoutCrashing() = runTest {
        val provider = SupabaseProvider(url = "", anonKey = "")
        val repository = GoalRepository(provider, AuthRepository(provider))

        val results = listOf(
            repository.templates(),
            repository.startGoal(groupId, "x"),
            repository.activeGoals(),
            repository.submitDailyResult(goalId, monday, met = true, showName = true),
            repository.submitWeeklyGain(groupId, monday, 1),
            repository.groupWeeklyGain(groupId, monday),
            repository.postWeeklyRecap(groupId, monday)
        )

        for (result in results) assertEquals(RemoteError.Kind.OFFLINE, errorKind(result))
    }
}
