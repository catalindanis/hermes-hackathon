package app.unscroll.ui.quests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.unscroll.R

@Composable
fun QuestsScreen(uiState: QuestsUiState, onDone: (String) -> Unit, modifier: Modifier = Modifier) {
    if (uiState.isLoading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader(R.string.quests_week_title, R.string.quests_week_body) }
        items(uiState.quests, key = { "quest_${it.id}" }) { QuestCard(it) }
        item { SectionHeader(R.string.quests_ideas_title, R.string.quests_ideas_body, Modifier.padding(top = 12.dp)) }
        if (uiState.saveFailed) {
            item { Text(stringResource(R.string.quests_save_failed), style = MaterialTheme.typography.bodyMedium) }
        }
        items(uiState.suggestions, key = { "suggestion_${it.id}" }) { SuggestionRow(it, onDone) }
    }
}

@Composable
private fun SectionHeader(title: Int, body: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() }
        )
        Text(text = stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun QuestCard(quest: QuestItem) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = catalogString(quest.titleKey), style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(
                progress = { quest.count.toFloat() / quest.target },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (quest.completed) {
                    stringResource(R.string.quests_completed)
                } else {
                    stringResource(R.string.quests_progress, quest.count, quest.target)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SuggestionRow(suggestion: SuggestionItem, onDone: (String) -> Unit) {
    val title = suggestion.hobby
        ?.let { stringResource(R.string.quests_hobby_step_named, stringResource(it.label)) }
        ?: catalogString(suggestion.titleKey)
    val doneDescription = stringResource(
        if (suggestion.doneToday) R.string.quests_done_today_description else R.string.quests_mark_done_description,
        title
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Button(
            onClick = { onDone(suggestion.id) },
            enabled = !suggestion.doneToday,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = doneDescription }
        ) {
            Text(stringResource(if (suggestion.doneToday) R.string.quests_done_today else R.string.quests_done))
        }
    }
}
