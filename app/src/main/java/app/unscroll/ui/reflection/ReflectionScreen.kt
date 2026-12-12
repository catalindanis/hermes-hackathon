package app.unscroll.ui.reflection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.engine.insights.Experiment
import app.unscroll.ui.quests.catalogString

@Composable
fun ReflectionScreen(uiState: ReflectionUiState, onTry: () -> Unit, modifier: Modifier = Modifier) {
    if (uiState.isLoading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.reflection_title), style = MaterialTheme.typography.headlineMedium)
        if (uiState.loadFailed) {
            Text(stringResource(R.string.reflection_load_failed), style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(stringResource(R.string.reflection_intro), style = MaterialTheme.typography.bodyMedium)
            Insights(uiState)
            uiState.experiment?.let { ExperimentCard(it, uiState.isTrying, onTry) }
            if (uiState.saveFailed) {
                Text(stringResource(R.string.reflection_save_failed), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Insights(uiState: ReflectionUiState) {
    val sentences = uiState.insights.mapNotNull { InsightRenderers.byRuleId[it.ruleId]?.invoke(it.args) }
    if (sentences.isEmpty()) {
        Text(stringResource(R.string.reflection_no_insights), style = MaterialTheme.typography.bodyLarge)
    }
    sentences.forEach { sentence ->
        Card(Modifier.fillMaxWidth()) {
            Text(sentence, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ExperimentCard(experiment: Experiment, isTrying: Boolean, onTry: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.reflection_experiment_title), style = MaterialTheme.typography.titleMedium)
            Text(catalogString(experiment.textKey), style = MaterialTheme.typography.bodyLarge)
            if (isTrying) {
                Text(stringResource(R.string.reflection_trying), style = MaterialTheme.typography.labelLarge)
            } else {
                Button(onClick = onTry, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.reflection_try))
                }
            }
        }
    }
}
