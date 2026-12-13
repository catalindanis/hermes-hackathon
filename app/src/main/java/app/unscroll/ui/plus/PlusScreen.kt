package app.unscroll.ui.plus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import app.unscroll.AppContainer
import app.unscroll.R
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.nav.plusViewModelFactory
import app.unscroll.ui.theme.UnscrollColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The Plus screen with its view model. [key] keeps the paywall's copy apart from the one in the app's routes. */
@Composable
fun PlusRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenInvite: () -> Unit,
    modifier: Modifier = Modifier,
    key: String? = null
) {
    val viewModel: PlusViewModel = viewModel(key = key, factory = plusViewModelFactory(container))
    val uiState by viewModel.uiState.collectAsState()
    // Each time it is shown: on the paywall the view model outlives the page.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    PlusScreen(uiState, viewModel::onSubscribe, onBack, onOpenInvite, modifier)
}

/** Three plans, each with a demo button (no payment, no card fields), the person's access and the invite link. */
@Composable
fun PlusScreen(
    state: PlusUiState,
    onSubscribe: (PlusPlan) -> Unit,
    onBack: () -> Unit,
    onOpenInvite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.plus_title))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.access?.let { AccessText(it) }
            StatusText(stringResource(R.string.plus_intro))
            state.error?.let { error ->
                val text = if (state.offline) {
                    stringResource(R.string.plus_offline)
                } else {
                    stringResource(error.messageRes, *error.messageArgs.toTypedArray())
                }
                StatusText(text, color = UnscrollColors.AmberText)
            }
            state.offers.forEach { offer ->
                PlanCard(offer, subscribing = state.subscribing, onSubscribe = onSubscribe)
            }
            Text(
                stringResource(R.string.plus_no_payment),
                style = MaterialTheme.typography.bodyMedium,
                color = UnscrollColors.Label
            )
            SecondaryButton(
                stringResource(R.string.plus_invite),
                onOpenInvite,
                modifier = Modifier.fillMaxWidth()
            )
            StatusText(stringResource(R.string.plus_invite_hint), color = UnscrollColors.Label)
        }
    }
}

@Composable
private fun AccessText(line: AccessLine) {
    val text = when (line) {
        is AccessLine.PlusUntil -> stringResource(
            R.string.plus_until,
            line.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
        )
        is AccessLine.FreeDaysLeft -> pluralStringResource(R.plurals.plus_free_days_left, line.days, line.days)
        AccessLine.FreeDaysOver -> stringResource(R.string.plus_free_days_over)
    }
    Text(text, style = MaterialTheme.typography.titleMedium, color = UnscrollColors.Ink)
}

@Composable
private fun PlanCard(offer: PlanOffer, subscribing: PlusPlan?, onSubscribe: (PlusPlan) -> Unit) {
    val (name, period) = when (offer.plan) {
        PlusPlan.MONTHLY -> R.string.plus_plan_monthly to R.string.plus_per_month
        PlusPlan.YEARLY -> R.string.plus_plan_yearly to R.string.plus_per_year
        PlusPlan.ORGANISATION -> R.string.plus_plan_organisation to R.string.plus_per_member_year
    }
    UnscrollCard(outlined = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            offer.savePercent?.let { percent ->
                Surface(shape = CircleShape, color = UnscrollColors.TealSoft, contentColor = UnscrollColors.TealText) {
                    Text(
                        stringResource(R.string.plus_save, percent),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Text(
            stringResource(period, offer.price),
            style = MaterialTheme.typography.bodyLarge,
            color = UnscrollColors.Body
        )
        PrimaryButton(
            stringResource(R.string.plus_start_demo),
            onClick = { onSubscribe(offer.plan) },
            enabled = subscribing == null,
            busy = subscribing == offer.plan,
            height = 48.dp
        )
    }
}
