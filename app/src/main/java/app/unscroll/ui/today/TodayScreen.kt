package app.unscroll.ui.today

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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.engine.progress.TrendDirection
import app.unscroll.ui.components.CircleIconButton
import app.unscroll.ui.components.Clemi
import app.unscroll.ui.components.ClemiMood
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.ScreenTitle
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.SegmentBar
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.TabBarClearance
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.mandarin.MandarinCard
import app.unscroll.ui.theme.UnscrollColors
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

private const val MINUTES_PER_HOUR = 60

@Composable
fun TodayScreen(
    uiState: TodayUiState,
    onOpenReflection: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInvite: () -> Unit,
    onOpenPlus: () -> Unit,
    onMandarinShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isLoading) {
        LoadingScreen(modifier)
        return
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle(stringResource(greeting(uiState.partOfDay)), Modifier.weight(1f))
            CircleIconButton(UnscrollIcons.Gear, stringResource(R.string.today_settings), onOpenSettings, border = true)
        }
        if (uiState.loadFailed) {
            StatusText(stringResource(R.string.today_load_failed))
        } else {
            WeekStrip(uiState.week)
            uiState.mandarin?.let {
                MandarinCard(it, uiState.mandarinStages, onOpenInvite, onOpenPlus, onMandarinShown)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlanCard(uiState, Modifier.weight(1f))
                TrendCard(uiState, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(uiState.intentionalOpens.toString(), R.string.today_stat_intentional, Modifier.weight(1f))
                Stat(uiState.skippedOpens.toString(), R.string.today_stat_skipped, Modifier.weight(1f))
                Stat(uiState.goodDays.toString(), R.string.today_stat_good_days, Modifier.weight(1f))
            }
            if (uiState.isLearning) {
                UnscrollCard(color = UnscrollColors.TealSoft, spacing = 4.dp) {
                    Text(
                        stringResource(R.string.today_learning_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = UnscrollColors.TealText
                    )
                    Text(
                        stringResource(R.string.today_learning_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = UnscrollColors.TealText
                    )
                }
            }
        }
        InsightRow(onOpenReflection)
        Spacer(Modifier.height(TabBarClearance))
    }
}

@Composable
private fun WeekStrip(week: List<WeekDay>) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        week.forEach { day ->
            val name = day.date.dayOfWeek.getDisplayName(DateTextStyle.SHORT, Locale.getDefault())
            val isToday = day.mark == DayMark.TODAY
            val description = stringResource(dayDescription(day.mark), name)
            Column(
                Modifier
                    .weight(1f)
                    .height(78.dp)
                    .then(
                        if (isToday) {
                            Modifier
                                .background(Color.White, RoundedCornerShape(18.dp))
                                .border(2.dp, UnscrollColors.Ink, RoundedCornerShape(18.dp))
                        } else {
                            Modifier
                        }
                    )
                    .semantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (day.mark == DayMark.LATER) UnscrollColors.Quiet else UnscrollColors.Label,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
                DayDot(day.mark)
            }
        }
    }
}

@Composable
private fun DayDot(mark: DayMark) {
    val size = Modifier.size(26.dp)
    when (mark) {
        DayMark.GOOD -> Box(size.background(UnscrollColors.Teal, CircleShape), contentAlignment = Alignment.Center) {
            Icon(UnscrollIcons.Check, null, Modifier.size(14.dp), tint = Color.White)
        }
        DayMark.NOT_GOOD, DayMark.NO_DATA, DayMark.LATER -> Box(
            size.border(
                2.dp,
                if (mark ==
                    DayMark.NOT_GOOD
                ) {
                    UnscrollColors.EmptyDot
                } else {
                    UnscrollColors.Track
                },
                CircleShape
            )
        )
        DayMark.TODAY -> Box(
            size.drawBehind {
                drawCircle(
                    UnscrollColors.Ink,
                    radius = this.size.minDimension / 2 - 1.dp.toPx(),
                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
                )
            }
        )
    }
}

@Composable
private fun PlanCard(uiState: TodayUiState, modifier: Modifier) {
    UnscrollCard(modifier.heightIn(min = 178.dp), spacing = 6.dp) {
        SectionLabel(stringResource(R.string.today_your_plan))
        Text(
            if (uiState.planDone) {
                stringResource(R.string.today_plan_done, uiState.planWeek)
            } else {
                stringResource(R.string.today_plan_week, uiState.planWeek, uiState.planWeeks)
            },
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            stringResource(
                if (uiState.isLearning) R.string.today_friction_watching else R.string.today_friction_gentle
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = UnscrollColors.Body
        )
        Spacer(Modifier.weight(1f))
        SegmentBar(
            filled = uiState.planWeek.coerceAtMost(uiState.planWeeks),
            total = uiState.planWeeks,
            description = stringResource(R.string.today_plan_week, uiState.planWeek, uiState.planWeeks),
            gap = 4.dp
        )
    }
}

@Composable
private fun TrendCard(uiState: TodayUiState, modifier: Modifier) {
    UnscrollCard(modifier.heightIn(min = 178.dp), color = UnscrollColors.Ink, spacing = 6.dp) {
        SectionLabel(stringResource(R.string.today_this_week), color = UnscrollColors.OnInkMuted)
        Text(
            stringResource(trendText(uiState.trend)),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.today_minutes_today, timeText(uiState.targetMinutes)),
            style = MaterialTheme.typography.titleSmall,
            color = UnscrollColors.AmberOnInk
        )
    }
}

@Composable
private fun Stat(number: String, label: Int, modifier: Modifier) {
    UnscrollCard(modifier.semantics(mergeDescendants = true) {}, spacing = 2.dp, padding = PaddingValues(14.dp)) {
        Text(number, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = UnscrollColors.Label)
    }
}

@Composable
private fun InsightRow(onClick: () -> Unit) {
    UnscrollCard(color = UnscrollColors.AmberSoft, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Clemi(ClemiMood.WOW, size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionLabel(stringResource(R.string.today_insight), color = UnscrollColors.AmberText)
                Text(stringResource(R.string.today_insight_open), style = MaterialTheme.typography.titleSmall)
            }
            Icon(UnscrollIcons.Forward, null, Modifier.size(22.dp), tint = UnscrollColors.Ink)
        }
    }
}

private fun greeting(partOfDay: PartOfDay): Int = when (partOfDay) {
    PartOfDay.MORNING -> R.string.today_morning
    PartOfDay.AFTERNOON -> R.string.today_afternoon
    PartOfDay.EVENING -> R.string.today_evening
}

private fun dayDescription(mark: DayMark): Int = when (mark) {
    DayMark.GOOD -> R.string.today_day_good
    DayMark.NOT_GOOD -> R.string.today_day_not_good
    DayMark.NO_DATA -> R.string.today_day_no_data
    DayMark.TODAY -> R.string.today_day_today
    DayMark.LATER -> R.string.today_day_later
}

@Composable
internal fun timeText(minutes: Int): String = if (minutes < MINUTES_PER_HOUR) {
    stringResource(R.string.time_minutes, minutes)
} else {
    stringResource(R.string.time_hours, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

private fun trendText(trend: TrendDirection?): Int = when (trend) {
    TrendDirection.LESS -> R.string.today_trend_less
    TrendDirection.SAME -> R.string.today_trend_same
    TrendDirection.MORE -> R.string.today_trend_more
    null -> R.string.today_trend_none
}
