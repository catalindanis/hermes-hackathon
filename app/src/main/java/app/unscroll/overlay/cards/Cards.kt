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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.local.model.InterventionRating
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.ui.components.CircleIconButton
import app.unscroll.ui.components.Clemi
import app.unscroll.ui.components.ClemiMood
import app.unscroll.ui.components.IconBadge
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.components.SelectableTile
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.components.dotTexture
import app.unscroll.ui.theme.UnscrollColors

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
private val BigBlob = 320.dp
private val SmallBlob = 250.dp
private val MinBlob = 120.dp

/** About what the pause card needs under the breath at the default to large text sizes. */
private val BelowBreath = 440.dp
private const val BREATH_HALF_CYCLE_MS = 4_000
private const val BREATH_MIN_SCALE = 0.9f
private const val BREATH_MAX_SCALE = 1.04f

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

/** The breath before a feed app opens: two slow blobs, the question, and two equal answers. */
@Composable
fun PauseCard(state: CardUiState, prompt: String, reduceMotion: Boolean, actions: CardActions) {
    BoxWithConstraints(Modifier.fillMaxSize().background(UnscrollColors.Cream).dotTexture()) {
        // On a short screen or with large text the breath gives up its room first, so both answers stay in view.
        val breathSize = (maxHeight - BelowBreath).coerceIn(MinBlob, BigBlob)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Breath(reduceMotion, breathSize)
            Text(
                prompt,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                color = UnscrollColors.Ink
            )
            Text(
                stringResource(R.string.card_pause_either),
                style = MaterialTheme.typography.bodyLarge,
                color = UnscrollColors.Body,
                textAlign = TextAlign.Center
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
                            color = UnscrollColors.Label
                        )
                        TextButton(onClick = actions.onSkipCountdown, modifier = Modifier.heightIn(min = MinTouch)) {
                            Text(
                                stringResource(R.string.card_pause_skip),
                                style = MaterialTheme.typography.titleSmall,
                                color = UnscrollColors.Ink
                            )
                        }
                    }
                }
            }
            PrimaryButton(stringResource(R.string.card_pause_dont_need), actions.onDontNeed)
            SecondaryButton(
                stringResource(R.string.card_pause_open_anyway),
                actions.onOpenAnyway,
                modifier = Modifier.fillMaxWidth()
            )
            RatingTiles(state.rating, actions.onRate, compact = true)
        }
    }
}

/** The wind-down chip leaves like a notification: off either side or off the top. */
private val WindDownSwipe = setOf(SwipeDirection.LEFT, SwipeDirection.RIGHT, SwipeDirection.UP)

/** A small dark card at the top: the stopping point is near. Swiping it away is the same as OK. */
@Composable
fun WindDownCard(state: CardUiState, prompt: String, actions: CardActions) {
    Surface(
        Modifier.fillMaxWidth().swipeToClose(WindDownSwipe, actions.onClose).padding(12.dp),
        shape = RoundedCornerShape(24.dp),
        color = UnscrollColors.Ink,
        contentColor = Color.White,
        shadowElevation = 8.dp
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(UnscrollIcons.Moon, UnscrollColors.Amber)
                Text(
                    prompt,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                Surface(
                    onClick = actions.onClose,
                    shape = CircleShape,
                    color = Color.White,
                    contentColor = UnscrollColors.Ink,
                    modifier = Modifier.heightIn(min = MinTouch)
                ) {
                    Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.card_wind_down_ok), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            RatingTiles(state.rating, actions.onRate, compact = true)
        }
    }
}

@Composable
fun StoppingPointCard(state: CardUiState, prompt: String, actions: CardActions) {
    BottomSheet(ClemiMood.CALM, prompt, state.rating, actions) {
        PrimaryButton(stringResource(R.string.card_stop_ok), actions.onClose)
    }
}

@Composable
fun SoftLandingCard(state: CardUiState, prompt: String, actions: CardActions) {
    BottomSheet(ClemiMood.SMILE, prompt, state.rating, actions) {
        PrimaryButton(stringResource(R.string.card_landing_accept), actions.onAccept)
        SecondaryButton(
            stringResource(R.string.card_landing_not_now),
            actions.onClose,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * The cream sheet with a handle, the mascot, the prompt, the buttons and "Did this card help?". Dragging it down is
 * the same as its close button.
 */
@Composable
private fun BottomSheet(
    mood: ClemiMood,
    prompt: String,
    rating: InterventionRating?,
    actions: CardActions,
    buttons: @Composable () -> Unit
) {
    Surface(
        Modifier.fillMaxWidth().dragDownToClose(actions.onClose),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = UnscrollColors.Cream,
        contentColor = UnscrollColors.Ink,
        shadowElevation = 12.dp
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.width(40.dp).height(5.dp).background(UnscrollColors.Outline, CircleShape))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Clemi(mood, size = 64.dp)
                Text(prompt, modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                CircleIconButton(
                    UnscrollIcons.Close,
                    stringResource(R.string.card_close),
                    actions.onClose,
                    containerColor = Color.Transparent
                )
            }
            buttons()
            Box(Modifier.fillMaxWidth().height(2.dp).background(UnscrollColors.OutlineSoft))
            Text(
                stringResource(R.string.card_rating_question),
                style = MaterialTheme.typography.titleSmall,
                color = UnscrollColors.Label
            )
            RatingTiles(rating, actions.onRate)
        }
    }
}

/**
 * "This helped" / "Annoying" as two tiles. Tapping the selected one again clears it. [compact] makes them pills,
 * for the cards with less room.
 */
@Composable
fun RatingTiles(rating: InterventionRating?, onRate: (InterventionRating) -> Unit, compact: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RatingTile(
                InterventionRating.HELPED,
                UnscrollIcons.ThumbUp,
                R.string.card_rating_helped,
                rating,
                onRate,
                compact
            )
            RatingTile(
                InterventionRating.ANNOYING,
                UnscrollIcons.ThumbDown,
                R.string.card_rating_annoying,
                rating,
                onRate,
                compact
            )
        }
        if (rating != null && !compact) {
            Text(
                stringResource(R.string.card_rating_thanks),
                style = MaterialTheme.typography.bodyMedium,
                color = UnscrollColors.Teal
            )
        }
    }
}

@Composable
private fun RatingTile(
    value: InterventionRating,
    icon: ImageVector,
    label: Int,
    rating: InterventionRating?,
    onRate: (InterventionRating) -> Unit,
    compact: Boolean
) {
    val selected = rating == value
    val size = if (compact) Modifier.heightIn(min = MinTouch) else Modifier.width(120.dp).height(84.dp)
    SelectableTile(
        selected = selected,
        onClick = { onRate(value) },
        modifier = size,
        shape = RoundedCornerShape(if (compact) 24.dp else 20.dp),
        showCheck = !compact
    ) {
        val content = UnscrollColors.Ink
        if (compact) {
            Row(
                Modifier.align(Alignment.Center).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, null, Modifier.size(18.dp), tint = content)
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = content)
            }
        } else {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, null, Modifier.size(24.dp), tint = content)
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = content)
            }
        }
    }
}

/**
 * Two amber blobs that grow and shrink slowly to pace a breath. Static when the person turned animations off. The
 * inner one is a lighter orange than Clemi, so Clemi stands out on it.
 */
@Composable
private fun Breath(reduceMotion: Boolean, size: Dp) {
    val description = stringResource(R.string.card_pause_breath_description)
    val scale = if (reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "breath")
        val animated by transition.animateFloat(
            initialValue = BREATH_MIN_SCALE,
            targetValue = BREATH_MAX_SCALE,
            animationSpec = infiniteRepeatable(
                tween(BREATH_HALF_CYCLE_MS, easing = FastOutSlowInEasing),
                RepeatMode.Reverse
            ),
            label = "breathScale"
        )
        animated
    }
    val shrink = size / BigBlob
    Box(Modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Blob(size, UnscrollColors.AmberPale, scale)
        Blob(SmallBlob * shrink, UnscrollColors.AmberBright, scale)
        Clemi(ClemiMood.CALM, size = 96.dp * shrink)
    }
}

@Composable
private fun Blob(size: Dp, color: Color, scale: Float) {
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(color, RoundedCornerShape(percent = 46))
    )
}
