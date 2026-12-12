package app.unscroll.demo

import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.engine.time.Clock
import app.unscroll.ui.groups.FakeGroupsData
import app.unscroll.ui.groups.goal
import app.unscroll.ui.groups.group
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

private const val CURFEW = "no_phone_after_11pm"

class DemoGroupSeederTest {
    private val data = FakeGroupsData()
    private val clock = object : Clock {
        override val zone: ZoneId = ZoneOffset.UTC
        override fun now(): Instant = Instant.parse("2026-12-12T12:00:00Z")
    }
    private val seeder = DemoGroupSeeder(data, clock)

    @Test
    fun createsTheGroupAndTheCurfewGoal() = runTest {
        val seeded = seeder.seed().getOrThrow()

        assertEquals("Night Owls", seeded.name)
        assertEquals(
            listOf("setDisplayName:🦊 Ana", "createGroup:Night Owls:🦉", "startGoal:new:$CURFEW"),
            data.calls
        )
    }

    @Test
    fun aSecondRunReusesBoth() = runTest {
        seeder.seed()
        data.calls.clear()

        seeder.seed().getOrThrow()

        assertEquals(emptyList(), data.calls)
    }

    @Test
    fun keepsTheNameAndFindsTheGroupWhateverItsCase() = runTest {
        data.name = "🐢 Maria"
        data.groups += group("g1", name = "Night owls")
        data.goals += goal("done", CURFEW, LocalDate.of(2026, 12, 8), GoalStatus.SUCCEEDED)

        assertEquals("g1", seeder.seed().getOrThrow().id)

        assertEquals(emptyList(), data.calls)
    }

    @Test
    fun startsANewGoalWhenTheOldOneIsOver() = runTest {
        data.name = "🐢 Maria"
        data.groups += group("g1")
        data.goals += goal("old", CURFEW, LocalDate.of(2026, 12, 1))

        seeder.seed().getOrThrow()

        assertEquals(listOf("startGoal:g1:$CURFEW"), data.calls)
    }

    @Test
    fun aFailureIsReportedAndNothingElseIsTried() = runTest {
        data.failures["createGroup"] = RemoteError.Kind.NETWORK

        val error = seeder.seed().exceptionOrNull()

        assertTrue(error is RemoteError && error.kind == RemoteError.Kind.NETWORK)
        assertTrue(data.calls.none { it.startsWith("startGoal") })
    }
}
