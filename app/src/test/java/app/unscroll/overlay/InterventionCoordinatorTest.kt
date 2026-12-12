package app.unscroll.overlay

import app.unscroll.data.local.model.InterventionRating
import app.unscroll.engine.bandit.VariantSelector
import app.unscroll.engine.catalog.Prompt
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.friction.FrictionInputs
import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.interventions.InterventionPolicy
import app.unscroll.engine.interventions.SessionContext
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.time.FakeClock
import app.unscroll.overlay.cards.CardRecorder
import app.unscroll.sensing.SensingEvent
import java.time.Instant
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class InterventionCoordinatorTest {
    private val start = Instant.parse("2026-12-12T20:00:00Z")
    private val clock = FakeClock(start)
    private val config = AppConfig()
    private val prompts = PromptCatalog(
        listOf(
            Prompt("pause_a", InterventionId.OPEN_PAUSE, "p_a"),
            Prompt("pause_b", InterventionId.OPEN_PAUSE, "p_b"),
            Prompt("stop_a", InterventionId.STOPPING_POINT, "s_a"),
            Prompt("landing_a", InterventionId.SOFT_LANDING, "l_a"),
            Prompt("landing_b", InterventionId.SOFT_LANDING, "l_b")
        )
    )
    private val surface = FakeSurface()
    private val recorder = FakeRecorder()

    private fun TestScope.coordinator() = InterventionCoordinator(
        InterventionPolicy(config, VariantSelector(config.bandit, Random(7)), prompts),
        surface,
        recorder,
        clock,
        backgroundScope
    )

    private fun context(minutes: Double, week: Int = 3, sessionStart: Instant = start) =
        SessionContext(PKG, sessionStart, FrictionInputs(minutes, opensToday = 2.0, planWeek = week, false))

    @Test
    fun openShowsTheBreathPauseWithTheOpenId() = runTest {
        coordinator().onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))

        assertEquals(listOf(InterventionId.OPEN_PAUSE to OPEN_ID), surface.cards.map { it.first.id to it.second })
        assertTrue(surface.ambient.isEmpty())
    }

    @Test
    fun observationWeekShowsNoPause() = runTest {
        coordinator().onEvent(SensingEvent.Opened(context(0.0, week = 1), OPEN_ID))

        assertTrue(surface.cards.isEmpty())
    }

    @Test
    fun ticksRenderTheLayersEveryTimeAndLogThemOncePerSession() = runTest {
        val coordinator = coordinator()
        coordinator.onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))
        coordinator.onEvent(SensingEvent.Tick(context(20.0)))
        coordinator.onEvent(SensingEvent.Tick(context(20.1)))
        runCurrent()

        assertEquals(2, surface.ambient.size)
        val ids = surface.ambient.last().map { it.id }
        assertTrue(InterventionId.TIME_BAR in ids && InterventionId.TINT_FADE in ids)
        // The first tick also crosses the 10-minute pulse.
        assertEquals(
            listOf(InterventionId.TIME_BAR, InterventionId.HAPTIC_PULSE, InterventionId.TINT_FADE),
            recorder.shows
        )

        coordinator.onEvent(SensingEvent.Tick(context(1.0, sessionStart = start.plusSeconds(3_600))))
        runCurrent()
        assertEquals(InterventionId.TIME_BAR, recorder.shows.last())
        assertEquals(4, recorder.shows.size)
    }

    @Test
    fun cuesThatDidNotReachTheScreenAreNotLogged() = runTest {
        val coordinator = coordinator()
        surface.hidden = setOf(InterventionId.TINT_FADE)
        coordinator.onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))
        coordinator.onEvent(SensingEvent.Tick(context(20.0)))
        runCurrent()

        assertEquals(listOf(InterventionId.TIME_BAR, InterventionId.HAPTIC_PULSE), recorder.shows)
    }

    @Test
    fun cardsFromTicksAreShown() = runTest {
        val coordinator = coordinator()
        coordinator.onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))
        coordinator.onEvent(SensingEvent.Tick(context(25.0)))

        assertEquals(InterventionId.STOPPING_POINT, surface.cards.last().first.id)
    }

    @Test
    fun aDismissedPauseLeadsToASoftLanding() = runTest {
        val coordinator = coordinator()
        coordinator.onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))

        coordinator.onDismissed(InterventionId.OPEN_PAUSE)

        assertEquals(InterventionId.SOFT_LANDING, surface.cards.last().first.id)
    }

    @Test
    fun dismissalWithoutASessionShowsNothing() = runTest {
        coordinator().onDismissed(InterventionId.OPEN_PAUSE)

        assertTrue(surface.cards.isEmpty())
    }

    @Test
    fun closeClearsTheLayersAndKeepsOnlyTheSoftLanding() = runTest {
        val coordinator = coordinator()
        coordinator.onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))
        coordinator.onEvent(SensingEvent.Closed(PKG, start))

        assertEquals(1, surface.clears)
        assertEquals(setOf(InterventionId.SOFT_LANDING), surface.kept.last())
    }

    @Test
    fun aNewOpenRemovesCardsLeftFromBefore() = runTest {
        coordinator().onEvent(SensingEvent.Opened(context(0.0), OPEN_ID))

        assertEquals(emptySet(), surface.kept.single())
    }

    private class FakeSurface : InterventionSurface {
        val ambient = mutableListOf<List<InterventionDecision>>()
        val cards = mutableListOf<Pair<InterventionDecision, Long?>>()
        val kept = mutableListOf<Set<InterventionId>>()
        var clears = 0

        /** Ids left off the screen, as without a permission. */
        var hidden = emptySet<InterventionId>()

        override fun renderAmbient(decisions: List<InterventionDecision>): Set<InterventionId> {
            ambient += decisions
            return decisions.map { it.id }.toSet() - hidden
        }

        override fun clearAmbient() {
            clears++
        }

        override fun showCard(decision: InterventionDecision, openId: Long?): Boolean {
            cards += decision to openId
            return true
        }

        override fun hideCardsExcept(keep: Set<InterventionId>) {
            kept += keep
        }
    }

    private class FakeRecorder : CardRecorder {
        val shows = mutableListOf<InterventionId>()

        override suspend fun shown(interventionId: InterventionId, variantId: String, at: Instant): Long {
            shows += interventionId
            return shows.size.toLong()
        }

        override suspend fun rated(showId: Long, rating: InterventionRating?) = Unit

        override suspend fun dismissed(showId: Long) = Unit

        override suspend fun openOutcome(openId: Long, outcome: OpenOutcome) = Unit

        override suspend fun suggestionDone(suggestionId: String, at: Instant) = Unit
    }

    private companion object {
        const val PKG = "com.instagram.android"
        const val OPEN_ID = 11L
    }
}
