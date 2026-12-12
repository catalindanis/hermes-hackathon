package app.unscroll.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.R

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    versionName: String,
    onVersionTap: () -> Unit,
    onEnableDemo: () -> Unit,
    onDisableDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (uiState.isLoading) {
            CircularProgressIndicator()
            return@Column
        }
        Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.placeholder_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        if (uiState.showDemo) DemoSection(uiState, onEnableDemo, onDisableDemo)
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
private fun DemoSection(uiState: SettingsUiState, onEnable: () -> Unit, onDisable: () -> Unit) {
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
}
