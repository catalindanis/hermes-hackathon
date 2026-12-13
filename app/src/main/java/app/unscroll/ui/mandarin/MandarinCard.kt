package app.unscroll.ui.mandarin

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.engine.mandarin.MandarinState
import app.unscroll.ui.components.Clemi
import app.unscroll.ui.components.ClemiMood
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.clemiArtStage
import app.unscroll.ui.theme.UnscrollColors
import kotlinx.coroutines.launch

private const val GROW_MS = 900
private const val START_SCALE = 0.75f

/**
 * Clemi's growth on Today. When the stage has grown, a short scale-and-leaf animation plays (none when animations
 * are off) and then [onShown] is called.
 */
@Composable
fun MandarinCard(
    mandarin: MandarinState,
    stages: Int,
    onOpenInvite: () -> Unit,
    onOpenPlus: () -> Unit,
    onShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Starts small when it is about to grow, so the full size doesn't flash for a frame first.
    val growth = remember { Animatable(if (mandarin.grew && ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(mandarin.stage, mandarin.grew) {
        if (mandarin.grew && ValueAnimator.areAnimatorsEnabled()) {
            growth.snapTo(0f)
            growth.animateTo(1f, tween(GROW_MS, easing = FastOutSlowInEasing))
        } else {
            growth.snapTo(1f)
        }
        if (mandarin.grew) shown()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }

    val number = mandarin.stage + 1
    val next = nextStep(mandarin)
    val description = stringResource(R.string.mandarin_description, number, stages, next)
    UnscrollCard(modifier) {
        // Read as one description, so TalkBack doesn't say the stage twice.
        Row(
            Modifier.clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Clemi(
                ClemiMood.SMILE,
                Modifier.scale(START_SCALE + (1f - START_SCALE) * growth.value),
                size = 96.dp,
                stage = clemiArtStage(mandarin.stage, stages),
                leafGrowth = growth.value
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(stringResource(R.string.mandarin_title))
                Text(
                    stringResource(R.string.mandarin_stage, number, stages),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(next, style = MaterialTheme.typography.bodyMedium, color = UnscrollColors.Body)
            }
        }
        // Inviting is open at every stage, from day 1 (ADR 0007). There is no harvest.
        TextButton(onOpenInvite, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.mandarin_invite), color = UnscrollColors.Ink)
        }
        if (mandarin.ripe) {
            TextButton(
                onClick = {
                    if (!sharing) {
                        sharing = true
                        scope.launch {
                            makeAndShareRipeCard(context)
                            sharing = false
                        }
                    }
                },
                Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.mandarin_share), color = UnscrollColors.Ink)
            }
            TextButton(onOpenPlus, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.mandarin_plus), color = UnscrollColors.Ink)
            }
        }
    }
}

/** What holds the next stage back: good days or the plan week. */
@Composable
private fun nextStep(mandarin: MandarinState): String {
    val days = mandarin.goodDaysToNext
    val week = mandarin.nextStageWeek
    return when {
        days != null -> pluralStringResource(R.plurals.mandarin_days_to_next, days, days)
        week != null -> stringResource(R.string.mandarin_next_week, week)
        else -> stringResource(R.string.mandarin_ripe)
    }
}
