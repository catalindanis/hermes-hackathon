package app.unscroll.overlay.cards

import app.unscroll.engine.catalog.Prompt
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.catalog.Suggestion
import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class CardMapperTest {
    private val prompts = PromptCatalog(
        listOf(
            Prompt("pause_a", InterventionId.OPEN_PAUSE, "prompt_pause_a"),
            Prompt("wind_a", InterventionId.WIND_DOWN, "prompt_wind_a"),
            Prompt("stop_a", InterventionId.STOPPING_POINT, "prompt_stop_a"),
            Prompt("landing_a", InterventionId.SOFT_LANDING, "prompt_landing_a")
        )
    )
    private val water = Suggestion("water", "suggestion_water", "suggestion_water_next")

    private fun map(id: InterventionId, variant: String, params: Map<String, Double> = emptyMap()) =
        CardMapper.toUiState(InterventionDecision(id, variant, params), prompts, water, defaultPauseSeconds = 3)

    @Test
    fun pauseCountsDownTheSecondsFromTheDecision() {
        val card = map(InterventionId.OPEN_PAUSE, "pause_a", mapOf(CardMapper.PARAM_SECONDS to 6.0))
        assertEquals(CardUiState(InterventionId.OPEN_PAUSE, "pause_a", "prompt_pause_a", secondsLeft = 6), card)
    }

    @Test
    fun pauseWithoutSecondsUsesTheConfigDefault() {
        assertEquals(3, map(InterventionId.OPEN_PAUSE, "pause_a")?.secondsLeft)
    }

    @Test
    fun negativeSecondsBecomeZero() {
        assertEquals(0, map(InterventionId.OPEN_PAUSE, "pause_a", mapOf(CardMapper.PARAM_SECONDS to -2.0))?.secondsLeft)
    }

    @Test
    fun windDownAndStoppingPointCarryOnlyTheirPrompt() {
        assertEquals(
            CardUiState(InterventionId.WIND_DOWN, "wind_a", "prompt_wind_a"),
            map(InterventionId.WIND_DOWN, "wind_a")
        )
        assertEquals(
            CardUiState(InterventionId.STOPPING_POINT, "stop_a", "prompt_stop_a"),
            map(InterventionId.STOPPING_POINT, "stop_a")
        )
    }

    @Test
    fun softLandingCarriesTheSuggestion() {
        val card = map(InterventionId.SOFT_LANDING, "landing_a")
        assertEquals("water", card?.suggestionId)
        assertEquals("suggestion_water_next", card?.suggestionKey)
    }

    @Test
    fun softLandingWithoutASuggestionIsNotShown() {
        val decision = InterventionDecision(InterventionId.SOFT_LANDING, "landing_a", emptyMap())
        assertNull(CardMapper.toUiState(decision, prompts, suggestion = null, defaultPauseSeconds = 3))
    }

    @Test
    fun ambientInterventionsAreNotCards() {
        assertNull(map(InterventionId.TINT_FADE, "pause_a"))
        assertNull(map(InterventionId.TIME_BAR, "pause_a"))
    }

    @Test
    fun unknownOrMismatchedVariantsAreNotShown() {
        assertNull(map(InterventionId.OPEN_PAUSE, "missing"))
        assertNull(map(InterventionId.OPEN_PAUSE, "wind_a"))
    }
}
