package app.unscroll.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.onboarding.appName

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onTargetChange: (String, Boolean) -> Unit,
    onTimingChange: (Timing, Boolean) -> Unit,
    versionName: String,
    onVersionTap: () -> Unit,
    onEnableDemo: () -> Unit,
    onDisableDemo: () -> Unit,
    onEvaluateToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (uiState.isLoading) {
            CircularProgressIndicator()
            return@Column
        }
        Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineMedium)
        if (uiState.saveFailed) {
            Text(stringResource(R.string.settings_save_failed), style = MaterialTheme.typography.bodyMedium)
        }

        Section(R.string.settings_apps_title) {
            uiState.targets.forEach { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = target.selected, role = Role.Checkbox) {
                            onTargetChange(target.packageName, it)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Checkbox(checked = target.selected, onCheckedChange = null)
                    Text(appName(target.packageName), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        Section(R.string.settings_timings_title) {
            uiState.timings.forEach { TimingRow(it, onTimingChange) }
        }

        Section(R.string.settings_grayscale_title) {
            Text(stringResource(R.string.settings_grayscale_body), style = MaterialTheme.typography.bodyMedium)
            SelectionContainer {
                Text(
                    stringResource(R.string.settings_grayscale_command),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Section(R.string.settings_privacy_title) {
            Text(stringResource(R.string.settings_privacy_local), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.settings_privacy_groups), style = MaterialTheme.typography.bodyMedium)
        }

        if (uiState.showDemo) DemoSection(uiState, onEnableDemo, onDisableDemo, onEvaluateToday)
        Text(
            stringResource(R.string.settings_version, versionName),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onVersionTap)
                .heightIn(min = 48.dp)
                .wrapContentHeight()
        )
    }
}

@Composable
private fun DemoSection(
    uiState: SettingsUiState,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onEvaluateToday: () -> Unit
) {
    Text(stringResource(R.string.demo_title), style = MaterialTheme.typography.titleLarge)
    Text(
        stringResource(R.string.demo_body),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center
    )
    Button(onClick = onEnable, enabled = !uiState.busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (uiState.demoMode) R.string.demo_reseed else R.string.demo_enable))
    }
    if (uiState.demoMode) {
        OutlinedButton(onClick = onDisable, enabled = !uiState.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.demo_disable))
        }
    }
    if (uiState.failed) Text(stringResource(R.string.demo_failed), style = MaterialTheme.typography.bodyMedium)

    Text(
        stringResource(R.string.demo_evaluate_body),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center
    )
    OutlinedButton(onClick = onEvaluateToday, enabled = !uiState.busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.demo_evaluate))
    }
    uiState.evaluation?.let {
        Text(evaluationText(it), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun evaluationText(evaluation: Evaluation): String = when (evaluation) {
    is Evaluation.Sent -> stringResource(R.string.demo_evaluate_sent, evaluation.results)
    Evaluation.NothingToSend -> stringResource(R.string.demo_evaluate_none)
    is Evaluation.Failed -> stringResource(evaluation.messageRes)
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun TimingRow(value: TimingValue, onChange: (Timing, Boolean) -> Unit) {
    val label = stringResource(timingLabel(value.timing))
    Column {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StepButton("−", stringResource(R.string.settings_less, label), value.canDecrease) {
                onChange(value.timing, false)
            }
            Text(stringResource(R.string.settings_minutes, value.minutes), style = MaterialTheme.typography.bodyLarge)
            StepButton("+", stringResource(R.string.settings_more, label), value.canIncrease) {
                onChange(value.timing, true)
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description }
    ) { Text(symbol) }
}

private fun timingLabel(timing: Timing): Int = when (timing) {
    Timing.FADE_START -> R.string.settings_fade_start
    Timing.FADE_END -> R.string.settings_fade_end
    Timing.STOPPING_POINT -> R.string.settings_stopping_point
    Timing.HAPTIC_INTERVAL -> R.string.settings_haptic_interval
}
