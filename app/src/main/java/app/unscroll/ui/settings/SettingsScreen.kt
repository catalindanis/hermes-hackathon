package app.unscroll.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.IconBadge
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.Stepper
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.onboarding.appName
import app.unscroll.ui.theme.UnscrollColors

private val DEMO_WEEKS = listOf(1, 4, 8)

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onTargetChange: (String, Boolean) -> Unit,
    onTimingChange: (Timing, Boolean) -> Unit,
    versionName: String,
    onVersionTap: () -> Unit,
    onEnableDemo: () -> Unit,
    onDisableDemo: () -> Unit,
    onJumpToWeek: (Int) -> Unit,
    onEvaluateToday: () -> Unit,
    onSetUpDemoGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.tab_settings))
        if (uiState.isLoading) {
            LoadingScreen()
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (uiState.saveFailed) StatusText(stringResource(R.string.settings_save_failed))

            SectionLabel(stringResource(R.string.settings_apps_title))
            UnscrollCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                uiState.targets.forEach { target ->
                    SwitchRow(
                        title = appName(target.packageName),
                        checked = target.selected,
                        onCheckedChange = { onTargetChange(target.packageName, it) }
                    )
                }
            }

            SectionLabel(stringResource(R.string.settings_cues_title))
            UnscrollCard(spacing = 4.dp) {
                uiState.timings.forEach { TimingRow(it, onTimingChange) }
            }

            GrayscaleCard()
            PrivacyCard()

            if (uiState.showDemo) {
                DemoCard(uiState, onEnableDemo, onDisableDemo, onJumpToWeek, onEvaluateToday, onSetUpDemoGroup)
            }
            Text(
                stringResource(R.string.settings_version, versionName),
                style = MaterialTheme.typography.bodySmall,
                color = UnscrollColors.Label,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onVersionTap)
                    .heightIn(min = 48.dp)
                    .wrapContentHeight()
            )
        }
    }
}

@Composable
private fun GrayscaleCard() {
    UnscrollCard(spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(UnscrollIcons.Contrast, UnscrollColors.AmberSoft)
            Text(stringResource(R.string.settings_grayscale_title), style = MaterialTheme.typography.titleSmall)
        }
        Text(
            stringResource(R.string.settings_grayscale_body),
            style = MaterialTheme.typography.bodyMedium,
            color = UnscrollColors.Body
        )
        SelectionContainer {
            Text(
                stringResource(R.string.settings_grayscale_command),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = UnscrollColors.Ink
            )
        }
    }
}

@Composable
private fun PrivacyCard() {
    UnscrollCard(color = UnscrollColors.TealSoft, spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(UnscrollIcons.Lock, Color.White, tint = UnscrollColors.Teal)
            Text(
                stringResource(R.string.settings_privacy_title),
                style = MaterialTheme.typography.titleSmall,
                color = UnscrollColors.TealText
            )
        }
        Text(
            stringResource(R.string.settings_privacy_summary),
            style = MaterialTheme.typography.bodyLarge,
            color = UnscrollColors.TealText
        )
        Text(
            stringResource(R.string.settings_privacy_local),
            style = MaterialTheme.typography.bodySmall,
            color = UnscrollColors.TealText
        )
        Text(
            stringResource(R.string.settings_privacy_groups),
            style = MaterialTheme.typography.bodySmall,
            color = UnscrollColors.TealText
        )
        Text(
            stringResource(R.string.settings_privacy_plus),
            style = MaterialTheme.typography.bodySmall,
            color = UnscrollColors.TealText
        )
    }
}

@Composable
private fun DemoCard(
    uiState: SettingsUiState,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onJumpToWeek: (Int) -> Unit,
    onEvaluateToday: () -> Unit,
    onSetUpDemoGroup: () -> Unit
) {
    UnscrollCard(color = UnscrollColors.Ink, spacing = 12.dp) {
        SectionLabel(stringResource(R.string.demo_title), color = UnscrollColors.AmberOnInk)
        Text(
            stringResource(R.string.demo_body),
            style = MaterialTheme.typography.bodyMedium,
            color = UnscrollColors.OnInkMuted
        )
        PrimaryButton(
            stringResource(if (uiState.demoMode) R.string.demo_reseed else R.string.demo_enable),
            onEnable,
            enabled = !uiState.busy,
            height = 48.dp,
            containerColor = UnscrollColors.Amber,
            contentColor = UnscrollColors.Ink
        )
        if (uiState.demoMode) {
            WeekJump(onJumpToWeek, enabled = !uiState.busy)
            SecondaryButton(
                stringResource(R.string.demo_disable),
                onDisable,
                enabled = !uiState.busy,
                onDark = true,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (uiState.failed) StatusText(stringResource(R.string.demo_failed), color = UnscrollColors.AmberOnInk)
        Text(
            stringResource(R.string.demo_group_body),
            style = MaterialTheme.typography.bodyMedium,
            color = UnscrollColors.OnInkMuted
        )
        SecondaryButton(
            stringResource(R.string.demo_group),
            onSetUpDemoGroup,
            enabled = !uiState.busy,
            onDark = true,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth()
        )
        uiState.demoGroup?.let { demoGroup ->
            // Selectable, so the code can be copied for the second phone and the reset script.
            SelectionContainer {
                StatusText(
                    when (demoGroup) {
                        is DemoGroup.Ready -> stringResource(R.string.demo_group_ready, demoGroup.inviteCode)
                        is DemoGroup.Failed -> stringResource(demoGroup.messageRes)
                    },
                    color = Color.White
                )
            }
        }
        Text(
            stringResource(R.string.demo_evaluate_body),
            style = MaterialTheme.typography.bodyMedium,
            color = UnscrollColors.OnInkMuted
        )
        SecondaryButton(
            stringResource(R.string.demo_evaluate),
            onEvaluateToday,
            enabled = !uiState.busy,
            onDark = true,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth()
        )
        uiState.evaluation?.let { StatusText(evaluationText(it), color = Color.White) }
    }
}

/** Buttons that reload the demo in a chosen week of the plan. */
@Composable
private fun WeekJump(onJumpToWeek: (Int) -> Unit, enabled: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DEMO_WEEKS.forEach { week ->
            SecondaryButton(
                stringResource(R.string.demo_week, week),
                { onJumpToWeek(week) },
                enabled = enabled,
                onDark = true,
                height = 48.dp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun evaluationText(evaluation: Evaluation): String = when (evaluation) {
    is Evaluation.Sent -> stringResource(R.string.demo_evaluate_sent, evaluation.results)
    Evaluation.NothingToSend -> stringResource(R.string.demo_evaluate_none)
    is Evaluation.Failed -> stringResource(evaluation.messageRes)
}

@Composable
private fun TimingRow(value: TimingValue, onChange: (Timing, Boolean) -> Unit) {
    val label = stringResource(timingLabel(value.timing))
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconBadge(timingIcon(value.timing), UnscrollColors.Cream, size = 36.dp, corner = 12.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Stepper(
            value = stringResource(R.string.settings_minutes, value.minutes),
            lessDescription = stringResource(R.string.settings_less, label),
            moreDescription = stringResource(R.string.settings_more, label),
            canDecrease = value.canDecrease,
            canIncrease = value.canIncrease,
            onDecrease = { onChange(value.timing, false) },
            onIncrease = { onChange(value.timing, true) }
        )
    }
}

@StringRes
private fun timingLabel(timing: Timing): Int = when (timing) {
    Timing.FADE_START -> R.string.settings_fade_start
    Timing.FADE_END -> R.string.settings_fade_end
    Timing.STOPPING_POINT -> R.string.settings_stopping_point
    Timing.HAPTIC_INTERVAL -> R.string.settings_haptic_interval
}

private fun timingIcon(timing: Timing) = when (timing) {
    Timing.FADE_START, Timing.FADE_END -> UnscrollIcons.Contrast
    Timing.STOPPING_POINT -> UnscrollIcons.Moon
    Timing.HAPTIC_INTERVAL -> UnscrollIcons.Buzz
}
