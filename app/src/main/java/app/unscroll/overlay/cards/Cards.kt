package app.unscroll.overlay.cards

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.local.model.InterventionRating
import app.unscroll.engine.interventions.InterventionId

/** The card's callbacks; the host wires them to [CardViewModel]. */
data class CardActions(
    val onRate: (InterventionRating) -> Unit = {},
    val onSkipCountdown: () -> Unit = {},
    val onDontNeed: () -> Unit = {},
    val onOpenAnyway: () -> Unit = {},
    val onAccept: () -> Unit = {},
    val onClose: () -> Unit = {}
)

private val MinTouch = 48.dp
private val BigTouch = 56.dp
private val BreathSize = 180.dp
private const val BREATH_HALF_CYCLE_MS = 4_000
private const val BREATH_MIN_SCALE = 0.6f

/** Shows the card for [state]. [prompt] is the resolved prompt text (with the suggestion filled in). */
@Composable
fun InterventionCard(state: CardUiState, prompt: String, reduceMotion: Boolean, actions: CardActions) {
    when (state.interventionId) {
        InterventionId.OPEN_PAUSE -> PauseCard(state, prompt, reduceMotion, actions)
        InterventionId.WIND_DOWN -> WindDownCard(state, prompt, actions)
        InterventionId.STOPPING_POINT -> StoppingPointCard(state, prompt, actions)
        InterventionId.SOFT_LANDING -> SoftLandingCard(state, prompt, actions)
        else -> Unit
    }
}

@Composable
fun PauseCard(state: CardUiState, prompt: String, reduceMotion: Boolean, actions: CardActions) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BreathingCircle(reduceMotion)
            Text(
                prompt,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
            // The row keeps its height when the countdown ends, so the buttons below never jump under a finger.
            Box(Modifier.heightIn(min = MinTouch), contentAlignment = Alignment.Center) {
                if (state.secondsLeft > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            pluralStringResource(
                                R.plurals.card_pause_seconds_left,
                                state.secondsLeft,
                                state.secondsLeft
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = actions.onSkipCountdown, modifier = Modifier.heightIn(min = MinTouch)) {
                            Text(stringResource(R.string.card_pause_skip))
                        }
                    }
                }
            }
            Button(
                onClick = actions.onDontNeed,
                modifier = Modifier.fillMaxWidth().heightIn(min = BigTouch)
            ) {
                Text(stringResource(R.string.card_pause_dont_need), style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onClick = actions.onOpenAnyway, modifier = Modifier.heightIn(min = MinTouch)) {
                Text(stringResource(R.string.card_pause_open_anyway))
            }
            RatingRow(state.rating, actions.onRate)
        }
    }
}

@Composable
fun WindDownCard(state: CardUiState, prompt: String, actions: CardActions) {
    Surface(
        Modifier.fillMaxWidth().padding(12.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    prompt,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                CloseButton(actions.onClose)
            }
            RatingRow(state.rating, actions.onRate)
        }
    }
}

@Composable
fun StoppingPointCard(state: CardUiState, prompt: String, actions: CardActions) {
    BottomCard(prompt, state.rating, actions) {
        Button(onClick = actions.onClose, modifier = Modifier.fillMaxWidth().heightIn(min = BigTouch)) {
            Text(stringResource(R.string.card_stop_ok))
        }
    }
}

@Composable
fun SoftLandingCard(state: CardUiState, prompt: String, actions: CardActions) {
    BottomCard(prompt, state.rating, actions) {
        Button(onClick = actions.onAccept, modifier = Modifier.fillMaxWidth().heightIn(min = BigTouch)) {
            Text(stringResource(R.string.card_landing_accept))
        }
        TextButton(onClick = actions.onClose, modifier = Modifier.heightIn(min = MinTouch)) {
            Text(stringResource(R.string.card_landing_not_now))
        }
    }
}

@Composable
private fun BottomCard(
    prompt: String,
    rating: InterventionRating?,
    actions: CardActions,
    buttons: @Composable () -> Unit
) {
    Surface(
        Modifier.fillMaxWidth().padding(12.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp
    ) {
        Column(
            Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    prompt,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                CloseButton(actions.onClose)
            }
            Column(
                Modifier.padding(end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { buttons() }
            RatingRow(rating, actions.onRate)
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    IconButton(onClick = onClose, modifier = Modifier.size(MinTouch)) {
        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.card_close))
    }
}

/** "This helped" / "Annoying". Tapping the selected one again clears it. */
@Composable
fun RatingRow(rating: InterventionRating?, onRate: (InterventionRating) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
            selected = rating == InterventionRating.HELPED,
            onClick = { onRate(InterventionRating.HELPED) },
            label = { Text(stringResource(R.string.card_rating_helped)) },
            modifier = Modifier.heightIn(min = MinTouch)
        )
        FilterChip(
            selected = rating == InterventionRating.ANNOYING,
            onClick = { onRate(InterventionRating.ANNOYING) },
            label = { Text(stringResource(R.string.card_rating_annoying)) },
            modifier = Modifier.heightIn(min = MinTouch)
        )
    }
}

/** Grows and shrinks slowly to pace a breath. Static when the person turned animations off. */
@Composable
private fun BreathingCircle(reduceMotion: Boolean) {
    val description = stringResource(R.string.card_pause_breath_description)
    val scale = if (reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "breath")
        val animated by transition.animateFloat(
            initialValue = BREATH_MIN_SCALE,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(BREATH_HALF_CYCLE_MS, easing = FastOutSlowInEasing),
                RepeatMode.Reverse
            ),
            label = "breathScale"
        )
        animated
    }
    Box(Modifier.size(BreathSize).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(BreathSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
        )
    }
}
