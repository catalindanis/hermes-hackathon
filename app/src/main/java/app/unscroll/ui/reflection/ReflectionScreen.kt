package app.unscroll.ui.reflection

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.R
import app.unscroll.engine.insights.Experiment
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.ScreenTitle
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.TabBarClearance
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.quests.catalogString
import app.unscroll.ui.theme.UnscrollColors
import app.unscroll.ui.today.DayMark
import app.unscroll.ui.today.WeekDay

private const val DAYS_PER_ROW = 7

@Composable
fun ReflectionScreen(uiState: ReflectionUiState, onTry: () -> Unit, modifier: Modifier = Modifier) {
    if (uiState.isLoading) {
        LoadingScreen(modifier)
        return
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            ScreenTitle(stringResource(R.string.reflection_title), Modifier.weight(1f))
            Text(
                stringResource(R.string.today_plan_week, uiState.planWeek, uiState.planWeeks),
                style = MaterialTheme.typography.titleSmall,
                color = UnscrollColors.Label
            )
        }
        if (uiState.loadFailed) {
            StatusText(stringResource(R.string.reflection_load_failed))
            return@Column
        }
        PlanTimeline(uiState.planWeek, uiState.planWeeks)
        GoodDaysCard(uiState)
        InsightCard(uiState, onTry)
        if (uiState.saveFailed) StatusText(stringResource(R.string.reflection_save_failed))
        Text(
            stringResource(R.string.reflection_intro),
            style = MaterialTheme.typography.bodySmall,
            color = UnscrollColors.Label
        )
        Spacer(Modifier.height(TabBarClearance))
    }
}

/** One node per plan week: done, now, or still to come. */
@Composable
private fun PlanTimeline(week: Int, weeks: Int) {
    val description = stringResource(R.string.today_plan_week, week, weeks)
    UnscrollCard(Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            (1..weeks).forEach { index ->
                if (index > 1) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (index <= week) UnscrollColors.Teal else UnscrollColors.Track)
                    )
                }
                WeekNode(index, week)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.reflection_now),
                style = MaterialTheme.typography.labelSmall,
                color = UnscrollColors.Ink,
                modifier = Modifier
                    .background(UnscrollColors.Amber, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Text(
                stringResource(
                    if (week <=
                        1
                    ) {
                        R.string.reflection_phase_watching
                    } else {
                        R.string.reflection_phase_friction
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = UnscrollColors.Body
            )
        }
    }
}

@Composable
private fun WeekNode(index: Int, current: Int) {
    val size = Modifier.size(26.dp)
    when {
        index < current -> Box(size.background(UnscrollColors.Teal, CircleShape), contentAlignment = Alignment.Center) {
            Icon(UnscrollIcons.Check, null, Modifier.size(13.dp), tint = Color.White)
        }
        index == current -> Box(
            size
                .border(4.dp, UnscrollColors.AmberSoft, CircleShape)
                .padding(4.dp)
                .background(UnscrollColors.Amber, CircleShape)
        )
        else -> Box(size.border(2.dp, UnscrollColors.EmptyDot, CircleShape))
    }
}

@Composable
private fun GoodDaysCard(uiState: ReflectionUiState) {
    UnscrollCard(spacing = 12.dp) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(uiState.goodDays.toString(), style = MaterialTheme.typography.displaySmall)
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    pluralStringResource(R.plurals.reflection_good_days, uiState.goodDays),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    stringResource(R.string.reflection_no_streak),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnscrollColors.Teal
                )
            }
        }
        MonthGrid(uiState.month)
    }
}

/** The month as dots, seven to a row from the 1st. Decorative: the number above says it. */
@Composable
private fun MonthGrid(month: List<WeekDay>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        month.chunked(DAYS_PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(DAYS_PER_ROW) { index ->
                    val dot = Modifier.size(22.dp)
                    val day = row.getOrNull(index)
                    Box(
                        when (day?.mark) {
                            null -> dot
                            DayMark.GOOD -> dot.background(UnscrollColors.Teal, CircleShape)
                            DayMark.TODAY -> dot.border(2.dp, UnscrollColors.Ink, CircleShape)
                            DayMark.NOT_GOOD, DayMark.NO_DATA -> dot.border(2.dp, UnscrollColors.EmptyDot, CircleShape)
                            DayMark.LATER -> dot.background(UnscrollColors.TrackLight, CircleShape)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InsightCard(uiState: ReflectionUiState, onTry: () -> Unit) {
    val sentences = uiState.insights.mapNotNull { InsightRenderers.byRuleId[it.ruleId]?.invoke(it.args) }
    UnscrollCard(
        color = UnscrollColors.Ink,
        shape = RoundedCornerShape(26.dp),
        padding = PaddingValues(20.dp),
        spacing = 14.dp
    ) {
        SectionLabel(stringResource(R.string.today_insight), color = UnscrollColors.AmberOnInk)
        if (sentences.isEmpty()) {
            Text(
                stringResource(R.string.reflection_no_insights),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
        }
        sentences.forEach {
            Text(
                it,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp, lineHeight = 26.sp),
                color = Color.White
            )
        }
        uiState.experiment?.let { ExperimentPart(it, uiState.isTrying, onTry) }
    }
}

@Composable
private fun ExperimentPart(experiment: Experiment, isTrying: Boolean, onTry: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(UnscrollColors.InkLine))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(UnscrollIcons.Flask, null, Modifier.size(24.dp), tint = UnscrollColors.AmberOnInk)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.reflection_experiment_title),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White
            )
            Text(
                catalogString(experiment.textKey),
                style = MaterialTheme.typography.bodyMedium,
                color = UnscrollColors.OnInkMuted
            )
        }
    }
    if (isTrying) {
        Text(
            stringResource(R.string.reflection_trying),
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            modifier = Modifier
                .background(UnscrollColors.InkSoft, CircleShape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    } else {
        PrimaryButton(
            stringResource(R.string.reflection_try),
            onTry,
            height = 48.dp,
            containerColor = UnscrollColors.Amber,
            contentColor = UnscrollColors.Ink
        )
    }
}
