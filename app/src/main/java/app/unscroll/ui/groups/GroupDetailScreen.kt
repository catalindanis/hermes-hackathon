package app.unscroll.ui.groups

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Member
import app.unscroll.ui.nav.Routes
import app.unscroll.ui.onboarding.appName
import app.unscroll.ui.quests.catalogString

@Composable
fun GroupDetailScreen(
    uiState: GroupDetailUiState,
    onPickGoal: () -> Unit,
    onCancelPick: () -> Unit,
    onStartGoal: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isLoading) {
        Loading(modifier)
        return
    }
    val context = LocalContext.current
    val group = uiState.group
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(group?.title() ?: stringResource(R.string.group_title)) }
        uiState.loadError?.let { item { ErrorMessage(it, onRetry = onRetry) } }
        if (group == null) return@LazyColumn

        item { InviteCard(group.inviteCode, onShare = { share(context, group.inviteCode) }) }

        item { SectionTitle(stringResource(R.string.group_members)) }
        items(uiState.members, key = { "member_${it.userId}" }) { MemberRow(it) }

        item { SectionTitle(stringResource(R.string.group_goals)) }
        if (uiState.goals.isEmpty()) {
            item { Text(stringResource(R.string.group_no_goals), style = MaterialTheme.typography.bodyMedium) }
        }
        items(uiState.goals, key = { "goal_${it.id}" }) { GoalCard(it) }
        // A failure is shown on the card that was tapped; here only when that card isn't on screen.
        val failedCardShown = uiState.picking &&
            uiState.canStartGoal &&
            uiState.openTemplates.any { it.id == uiState.failedId }
        if (!failedCardShown) {
            uiState.startError?.let { item { ErrorMessage(it) } }
        }

        if (!uiState.canStartGoal) return@LazyColumn
        if (!uiState.picking) {
            item {
                Button(onClick = onPickGoal, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.group_start_goal))
                }
            }
        } else {
            item { SectionTitle(stringResource(R.string.group_pick_goal)) }
            items(uiState.openTemplates, key = { "template_${it.id}" }) {
                TemplateCard(
                    it,
                    enabled = !uiState.starting,
                    busy = uiState.startingId == it.id,
                    error = uiState.startError.takeIf { _ -> uiState.failedId == it.id },
                    onStart = onStartGoal
                )
            }
            item { TextButton(onClick = onCancelPick) { Text(stringResource(R.string.group_cancel)) } }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() }
    )
}

@Composable
private fun InviteCard(code: String, onShare: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.group_invite_code), style = MaterialTheme.typography.titleSmall)
            Text(code, style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onShare) { Text(stringResource(R.string.group_share)) }
        }
    }
}

private fun share(context: Context, code: String) {
    val message = context.getString(R.string.group_share_text, "unscroll://${Routes.join(code)}", code)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.group_share)))
}

@Composable
private fun MemberRow(member: Member) {
    val name = member.displayName ?: stringResource(R.string.group_member_unnamed)
    Text(
        text = if (member.isMe) stringResource(R.string.group_member_you, name) else name,
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun GoalCard(goal: GoalItem) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(catalogString(goal.titleKey), style = MaterialTheme.typography.titleMedium)
            goal.threshold?.let { Text(thresholdText(it), style = MaterialTheme.typography.bodyMedium) }
            LinearProgressIndicator(
                progress = { goal.daysDone.toFloat() / goal.daysNeeded },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(R.string.group_goal_progress, goal.daysDone, goal.daysNeeded),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = when {
                    goal.reached -> stringResource(R.string.group_goal_reached)
                    goal.hasEnded -> stringResource(R.string.group_goal_ended)
                    else -> stringResource(R.string.group_goal_day, goal.dayNumber, goal.durationDays)
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun TemplateCard(
    template: TemplateItem,
    enabled: Boolean,
    busy: Boolean,
    error: RemoteError?,
    onStart: (String) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(catalogString(template.titleKey), style = MaterialTheme.typography.titleMedium)
            template.threshold?.let { Text(thresholdText(it), style = MaterialTheme.typography.bodyMedium) }
            Text(
                text = stringResource(R.string.group_template_days, template.requiredDays, template.durationDays),
                style = MaterialTheme.typography.bodyMedium
            )
            error?.let { ErrorMessage(it) }
            Button(onClick = { onStart(template.id) }, enabled = enabled) {
                if (busy) CircularProgressIndicator() else Text(stringResource(R.string.group_template_start))
            }
        }
    }
}

@Composable
private fun thresholdText(threshold: GoalThreshold): String = when (threshold) {
    is GoalThreshold.AppMinutes ->
        stringResource(R.string.goal_threshold_app, appName(threshold.packageName), threshold.minutes)
    is GoalThreshold.CategoryMinutes ->
        stringResource(R.string.goal_threshold_category, threshold.category, threshold.minutes)
    is GoalThreshold.Curfew -> stringResource(R.string.goal_threshold_curfew, threshold.from, threshold.to)
    is GoalThreshold.LessThanLastWeek -> stringResource(R.string.goal_threshold_less, threshold.minutes)
}
