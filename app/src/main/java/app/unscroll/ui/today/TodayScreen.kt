package app.unscroll.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.engine.progress.TrendDirection

private const val MINUTES_PER_HOUR = 60

@Composable
fun TodayScreen(uiState: TodayUiState, onOpenReflection: () -> Unit, modifier: Modifier = Modifier) {
    if (uiState.isLoading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (uiState.loadFailed) {
            Text(stringResource(R.string.today_load_failed), style = MaterialTheme.typography.bodyLarge)
        } else {
            Numbers(uiState)
        }
        OutlinedButton(onClick = onOpenReflection, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.today_see_week))
        }
    }
}

@Composable
private fun Numbers(uiState: TodayUiState) {
    Text(
        text = if (uiState.planDone) {
            stringResource(R.string.today_plan_done, uiState.planWeek)
        } else {
            stringResource(R.string.today_plan_week, uiState.planWeek, uiState.planWeeks)
        },
        style = MaterialTheme.typography.labelLarge
    )
    Text(
        text = if (uiState.totalOpens == 0) {
            stringResource(R.string.today_no_opens)
        } else {
            pluralStringResource(
                R.plurals.today_opens,
                uiState.totalOpens,
                uiState.intentionalOpens,
                uiState.totalOpens
            )
        },
        style = MaterialTheme.typography.headlineMedium
    )
    Text(timeText(uiState.targetMinutes), style = MaterialTheme.typography.bodyLarge)

    InfoCard {
        Text(
            text = if (uiState.goodDays == 0) {
                stringResource(R.string.today_good_days_none)
            } else {
                pluralStringResource(R.plurals.today_good_days, uiState.goodDays, uiState.goodDays)
            },
            style = MaterialTheme.typography.titleMedium
        )
        Text(stringResource(trendText(uiState.trend)), style = MaterialTheme.typography.bodyMedium)
    }

    if (uiState.isLearning) {
        InfoCard {
            Text(stringResource(R.string.today_learning_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.today_learning_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun timeText(minutes: Int): String = if (minutes < MINUTES_PER_HOUR) {
    stringResource(R.string.today_time_minutes, minutes)
} else {
    stringResource(R.string.today_time_hours, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

private fun trendText(trend: TrendDirection?): Int = when (trend) {
    TrendDirection.LESS -> R.string.today_trend_less
    TrendDirection.SAME -> R.string.today_trend_same
    TrendDirection.MORE -> R.string.today_trend_more
    null -> R.string.today_trend_none
}
