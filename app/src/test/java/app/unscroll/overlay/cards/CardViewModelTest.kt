package app.unscroll.overlay.cards

import app.unscroll.data.local.model.InterventionRating
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CardViewModelTest {
    private val now = Instant.parse("2026-12-12T20:00:00Z")
    private val clock = FakeClock(now)
    private val recorder = FakeRecorder()
    private val outcomes = mutableListOf<CardOutcome>()
    private val exits = mutableListOf<CardExit>()

    private val pause = CardUiState(InterventionId.OPEN_PAUSE, "pause_a", "prompt_pause_a", secondsLeft = 3)
    private val landing = CardUiState(
        InterventionId.SOFT_LANDING,
        "landing_a",
        "prompt_landing_a",
        suggestionId = "water",
        suggestionKey = "suggestion_water_next"
    )

    private fun TestScope.started(state: CardUiState, scope: CoroutineScope = backgroundScope) =
        CardViewModel(state, PKG, recorder, clock, scope, outcomes::add, exits::add).also {
            it.start()
            runCurrent()
        }

    @Test
    fun startRecordsTheShow() = runTest {
        started(pause)
        assertEquals(listOf(Shown(InterventionId.OPEN_PAUSE, "pause_a", now)), recorder.shows)
    }

    @Test
    fun countdownTicksEverySecondAndStopsAtZero() = runTest {
        val viewModel = started(pause)
        advanceTimeBy(1_001)
        assertEquals(2, viewModel.uiState.value.secondsLeft)
        advanceTimeBy(5_000)
        assertEquals(0, viewModel.uiState.value.secondsLeft)
    }

    @Test
    fun countdownCanBeSkipped() = runTest {
        val viewModel = started(pause)
        viewModel.skipCountdown()
        advanceTimeBy(2_000)
        assertEquals(0, viewModel.uiState.value.secondsLeft)
    }

    @Test
    fun dontNeedThisRecordsDismissedGoesHomeAndRewards() = runTest {
        val viewModel = started(pause)
        clock.set(now.plusSeconds(2))
        viewModel.dontNeedThis()
        runCurrent()
        assertEquals(listOf(Open(PKG, now.plusSeconds(2), OpenOutcome.DISMISSED)), recorder.opens)
        assertEquals(listOf(CardExit.WENT_HOME), exits)
        assertEquals(listOf(CardOutcome(InterventionId.OPEN_PAUSE, "pause_a", helped = true)), outcomes)
        assertTrue(viewModel.uiState.value.finished)
    }

    @Test
    fun openAnywayRecordsIntentionalAndCloses() = runTest {
        val viewModel = started(pause)
        viewModel.openAnyway()
        runCurrent()
        assertEquals(listOf(Open(PKG, now, OpenOutcome.INTENTIONAL)), recorder.opens)
        assertEquals(listOf(CardExit.CLOSED), exits)
        assertTrue(outcomes.isEmpty())
    }

    @Test
    fun onlyTheFirstEndingActionCounts() = runTest {
        val viewModel = started(pause)
        viewModel.openAnyway()
        viewModel.dontNeedThis()
        viewModel.close()
        runCurrent()
        assertEquals(1, recorder.opens.size)
        assertEquals(listOf(CardExit.CLOSED), exits)
    }

    @Test
    fun ratingWritesTheShowRatingAndReportsIt() = runTest {
        val viewModel = started(landing)
        viewModel.rate(InterventionRating.ANNOYING)
        runCurrent()
        assertEquals(listOf<Pair<Long, InterventionRating?>>(SHOW_ID to InterventionRating.ANNOYING), recorder.ratings)
        assertEquals(InterventionRating.ANNOYING, viewModel.uiState.value.rating)
        assertEquals(listOf(CardOutcome(InterventionId.SOFT_LANDING, "landing_a", helped = false)), outcomes)

        viewModel.rate(InterventionRating.HELPED)
        runCurrent()
        assertEquals<Pair<Long, InterventionRating?>>(SHOW_ID to InterventionRating.HELPED, recorder.ratings.last())
        assertEquals(1, outcomes.size)
    }

    @Test
    fun tappingTheSelectedRatingAgainClearsIt() = runTest {
        val viewModel = started(landing)
        viewModel.rate(InterventionRating.HELPED)
        viewModel.rate(InterventionRating.HELPED)
        runCurrent()
        assertEquals(
            listOf<Pair<Long, InterventionRating?>>(SHOW_ID to InterventionRating.HELPED, SHOW_ID to null),
            recorder.ratings
        )
        assertNull(viewModel.uiState.value.rating)
        assertEquals(1, outcomes.size)
    }

    @Test
    fun acceptingTheSoftLandingMarksTheSuggestionDone() = runTest {
        val viewModel = started(landing)
        viewModel.acceptSuggestion()
        runCurrent()
        assertEquals(listOf("water" to now), recorder.suggestions)
        assertEquals(listOf(CardExit.CLOSED), exits)
        assertTrue(recorder.opens.isEmpty())
    }

    @Test
    fun closingWritesNothingButTheShow() = runTest {
        val viewModel = started(landing)
        viewModel.close()
        runCurrent()
        assertEquals(1, recorder.shows.size)
        assertTrue(recorder.suggestions.isEmpty() && recorder.ratings.isEmpty() && recorder.opens.isEmpty())
        assertEquals(listOf(CardExit.CLOSED), exits)
    }

    @Test
    fun theBanditLearnsOncePerShow() = runTest {
        val viewModel = started(pause)
        viewModel.rate(InterventionRating.ANNOYING)
        viewModel.rate(InterventionRating.HELPED)
        viewModel.dontNeedThis()
        runCurrent()
        assertEquals(listOf(CardOutcome(InterventionId.OPEN_PAUSE, "pause_a", helped = false)), outcomes)
        assertEquals(2, recorder.ratings.size)
    }

    @Test
    fun closeAndDontNeedThisMarkTheShowDismissed() = runTest {
        started(landing).close()
        started(pause).dontNeedThis()
        runCurrent()
        assertEquals(listOf(SHOW_ID, SHOW_ID), recorder.dismissals)
    }

    @Test
    fun openAnywayAndAcceptAreNotDismissals() = runTest {
        started(pause).openAnyway()
        started(landing).acceptSuggestion()
        runCurrent()
        assertTrue(recorder.dismissals.isEmpty())
    }

    @Test
    fun ratingAfterTheCardEndedIsIgnored() = runTest {
        val viewModel = started(landing)
        viewModel.close()
        viewModel.rate(InterventionRating.HELPED)
        runCurrent()
        assertTrue(recorder.ratings.isEmpty() && outcomes.isEmpty())
    }

    @Test
    fun ratingBeforeStartIsIgnoredAndStartRecordsOnce() = runTest {
        val viewModel = CardViewModel(landing, PKG, recorder, clock, backgroundScope, outcomes::add, exits::add)
        viewModel.rate(InterventionRating.HELPED)
        viewModel.start()
        viewModel.start()
        runCurrent()
        assertEquals(1, recorder.shows.size)
        assertTrue(recorder.ratings.isEmpty())
    }

    @Test
    fun noOpenEventWithoutATargetOrOutsideThePause() = runTest {
        CardViewModel(pause, null, recorder, clock, backgroundScope, outcomes::add, exits::add).apply {
            start()
            dontNeedThis()
        }
        started(landing).dontNeedThis()
        runCurrent()
        assertTrue(recorder.opens.isEmpty())
    }

    private data class Shown(val id: InterventionId, val variant: String, val at: Instant)

    private data class Open(val pkg: String, val at: Instant, val outcome: OpenOutcome)

    private class FakeRecorder : CardRecorder {
        val shows = mutableListOf<Shown>()
        val ratings = mutableListOf<Pair<Long, InterventionRating?>>()
        val opens = mutableListOf<Open>()
        val dismissals = mutableListOf<Long>()
        val suggestions = mutableListOf<Pair<String, Instant>>()

        override suspend fun shown(interventionId: InterventionId, variantId: String, at: Instant): Long {
            shows += Shown(interventionId, variantId, at)
            return SHOW_ID
        }

        override suspend fun rated(showId: Long, rating: InterventionRating?) {
            ratings += showId to rating
        }

        override suspend fun dismissed(showId: Long) {
            dismissals += showId
        }

        override suspend fun openOutcome(pkg: String, at: Instant, outcome: OpenOutcome) {
            opens += Open(pkg, at, outcome)
        }

        override suspend fun suggestionDone(suggestionId: String, at: Instant) {
            suggestions += suggestionId to at
        }
    }

    private companion object {
        const val PKG = "com.instagram.android"
        const val SHOW_ID = 42L
    }
}
