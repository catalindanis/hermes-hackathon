package app.unscroll.ui.quests

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.components.CircleIconButton
import app.unscroll.ui.components.Clemi
import app.unscroll.ui.components.ClemiMood
import app.unscroll.ui.components.IconBadge
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.ProgressBar
import app.unscroll.ui.components.ScreenTitle
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.SelectableTile
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.TabBarClearance
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.onboarding.look
import app.unscroll.ui.theme.UnscrollColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val COLUMNS = 3

@Composable
fun QuestsScreen(
    uiState: QuestsUiState,
    onDone: (String) -> Unit,
    onDismissCelebration: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isLoading) {
        LoadingScreen(modifier)
        return
    }
    val celebration = uiState.celebration
    if (celebration != null) {
        QuestDone(celebration, onDismissCelebration, modifier)
        return
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenTitle(stringResource(R.string.quests_title))
        Text(
            stringResource(R.string.quests_body),
            style = MaterialTheme.typography.bodyLarge,
            color = UnscrollColors.Body
        )
        uiState.quests.forEach { QuestCard(it) }
        Row(
            Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionLabel(stringResource(R.string.quests_do_one_now))
            Text(
                stringResource(R.string.quests_tap_when_done),
                style = MaterialTheme.typography.bodySmall,
                color = UnscrollColors.Label
            )
        }
        if (uiState.saveFailed) StatusText(stringResource(R.string.quests_save_failed))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            uiState.suggestions.chunked(COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { SuggestionTile(it, onDone, Modifier.weight(1f)) }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(TabBarClearance))
    }
}

@Composable
private fun QuestCard(quest: QuestItem) {
    val look = questLook(quest.id)
    val title = catalogString(quest.titleKey)
    val progress = if (quest.completed) {
        stringResource(R.string.quests_completed)
    } else {
        stringResource(R.string.quests_progress, quest.count, quest.target)
    }
    UnscrollCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(look.first, look.second, size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(progress, style = MaterialTheme.typography.bodySmall, color = UnscrollColors.Label)
                ProgressBar(quest.count.toFloat() / quest.target, description = "$title, $progress")
            }
        }
    }
}

@Composable
private fun SuggestionTile(suggestion: SuggestionItem, onDone: (String) -> Unit, modifier: Modifier) {
    val title = suggestion.hobby
        ?.let { stringResource(R.string.quests_hobby_step_named, stringResource(it.label)) }
        ?: catalogString(suggestion.titleKey)
    val description = stringResource(
        if (suggestion.doneToday) R.string.quests_done_today_description else R.string.quests_mark_done_description,
        title
    )
    SelectableTile(
        selected = suggestion.doneToday,
        onClick = { onDone(suggestion.id) },
        enabled = !suggestion.doneToday,
        selectedColor = UnscrollColors.TealSoft,
        modifier = modifier.heightIn(min = 96.dp).semantics { contentDescription = description }
    ) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                suggestion.hobby?.look()?.icon ?: suggestionIcon(suggestion.id),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = UnscrollColors.Ink
            )
            Text(title, style = MaterialTheme.typography.bodySmall, color = UnscrollColors.Ink)
        }
    }
}

@Composable
private fun QuestDone(celebration: Celebration, onContinue: () -> Unit, modifier: Modifier) {
    BackHandler(onBack = onContinue)
    Column(
        modifier
            .fillMaxSize()
            .background(UnscrollColors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.fillMaxWidth()) {
            CircleIconButton(UnscrollIcons.Close, stringResource(R.string.action_close), onContinue, border = true)
        }
        Text(
            celebration.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
            style = MaterialTheme.typography.titleSmall,
            color = UnscrollColors.Label
        )
        ScreenTitle(stringResource(R.string.quest_done_title))
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(200.dp).background(UnscrollColors.AmberSoft, CircleShape))
            Confetti()
            Clemi(ClemiMood.SMILE, size = 120.dp)
        }
        val quest = celebration.quest
        if (quest != null) {
            val title = catalogString(quest.titleKey)
            val progress = stringResource(R.string.quests_progress, quest.count, quest.target)
            UnscrollCard(Modifier.fillMaxWidth(), spacing = 8.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(progress, style = MaterialTheme.typography.bodySmall, color = UnscrollColors.Label)
                }
                ProgressBar(quest.count.toFloat() / quest.target, description = "$title, $progress")
            }
        }
        Text(
            stringResource(if (quest != null) R.string.quest_done_step else R.string.quest_done_no_quest),
            style = MaterialTheme.typography.titleSmall,
            color = UnscrollColors.Teal,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton(stringResource(R.string.quest_done_continue), onContinue)
    }
}

/** A few still confetti pieces around the circle. Decorative. */
@Composable
private fun Confetti() {
    val pieces = listOf(
        Triple(-92, -70, UnscrollColors.Teal),
        Triple(88, -84, UnscrollColors.Coral),
        Triple(-100, 40, UnscrollColors.Blue),
        Triple(96, 52, UnscrollColors.Amber),
        Triple(-40, -104, UnscrollColors.Amber),
        Triple(30, 102, UnscrollColors.Teal)
    )
    pieces.forEach { (x, y, color) ->
        Box(
            Modifier
                .offset(x.dp, y.dp)
                .size(width = 10.dp, height = 6.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
    }
}

private fun questLook(id: String): Pair<ImageVector, Color> = when (id) {
    "move_a_little" -> UnscrollIcons.Stretch to UnscrollColors.TealSoft
    "stay_hydrated" -> UnscrollIcons.Drop to UnscrollColors.BlueSoft
    "reach_out" -> UnscrollIcons.Chat to UnscrollColors.AmberSoft
    "time_for_you" -> UnscrollIcons.Book to UnscrollColors.AmberPale
    "let_it_go" -> UnscrollIcons.Leaf to UnscrollColors.TealSoft
    else -> UnscrollIcons.Star to UnscrollColors.AmberSoft
}

private fun suggestionIcon(id: String): ImageVector = when (id) {
    "stretch" -> UnscrollIcons.Stretch
    "water" -> UnscrollIcons.Glass
    "text_friend" -> UnscrollIcons.Chat
    "walk" -> UnscrollIcons.Walk
    "book_page" -> UnscrollIcons.Book
    "hobby_step" -> UnscrollIcons.Pencil
    else -> UnscrollIcons.Star
}
