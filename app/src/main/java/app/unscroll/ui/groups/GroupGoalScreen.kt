package app.unscroll.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.R
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.CircleIconButton
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.PillChoice
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.SelectableTile
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.Stepper
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.quests.catalogString
import app.unscroll.ui.theme.UnscrollColors

private const val ONE_WEEK = 7
private const val TWO_WEEKS = 14

/** The goal's length and how many good days count as done. Pure, so the screen's rules are easy to test. */
data class GoalSetup(val durationDays: Int, val requiredDays: Int) {
    val canFewer: Boolean get() = requiredDays > 1
    val canMore: Boolean get() = requiredDays < durationDays

    fun withDuration(days: Int) = GoalSetup(days, requiredDays.coerceIn(1, days))

    fun fewer() = copy(requiredDays = (requiredDays - 1).coerceAtLeast(1))

    fun more() = copy(requiredDays = (requiredDays + 1).coerceAtMost(durationDays))

    companion object {
        /** A template's defaults, held to the one- or two-week choice the screen offers. */
        fun of(template: TemplateItem): GoalSetup {
            val days = if (template.durationDays > ONE_WEEK) TWO_WEEKS else ONE_WEEK
            return GoalSetup(days, template.requiredDays.coerceIn(1, days))
        }
    }
}

/** Pick a template, its length and threshold, invite friends, and start it. Goes back once it started. */
@Composable
fun GroupGoalScreen(
    uiState: GroupDetailUiState,
    onStart: (templateId: String, durationDays: Int, requiredDays: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val templates = uiState.openTemplates
    var pickedId by rememberSaveable { mutableStateOf<String?>(null) }
    var duration by rememberSaveable { mutableStateOf<Int?>(null) }
    var required by rememberSaveable { mutableStateOf<Int?>(null) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val picked = templates.firstOrNull { it.id == pickedId } ?: templates.firstOrNull()
    val setup = picked?.let { template ->
        val base = GoalSetup.of(template)
        val withDuration = duration?.let(base::withDuration) ?: base
        required?.let { withDuration.copy(requiredDays = it.coerceIn(1, withDuration.durationDays)) } ?: withDuration
    }

    LaunchedEffect(submitted, uiState.starting, uiState.startError) {
        if (submitted && !uiState.starting) {
            if (uiState.startError == null) onBack() else submitted = false
        }
    }

    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.group_goal_title))
        if (uiState.isLoading) {
            LoadingScreen()
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (templates.isEmpty()) StatusText(stringResource(R.string.group_goal_none_left))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                templates.forEach { template ->
                    SelectableTile(
                        selected = template.id == picked?.id,
                        onClick = {
                            pickedId = template.id
                            duration = null
                            required = null
                        },
                        role = Role.RadioButton,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    ) {
                        Column(Modifier.padding(start = 16.dp, end = 44.dp, top = 12.dp, bottom = 12.dp)) {
                            Text(catalogString(template.titleKey), style = MaterialTheme.typography.titleSmall)
                            template.threshold?.let {
                                Text(
                                    thresholdText(it),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = UnscrollColors.Label
                                )
                            }
                        }
                    }
                }
            }
            if (setup != null) {
                SetupCard(
                    setup,
                    onDuration = {
                        duration = it
                        required = setup.withDuration(it).requiredDays
                    },
                    onRequired = { required = it }
                )
            }
            uiState.group?.let { InviteCard(it.inviteCode) }
            uiState.startError?.let { ErrorMessage(it) }
            Spacer(Modifier.heightIn(min = 4.dp))
            PrimaryButton(
                stringResource(R.string.group_goal_start),
                onClick = {
                    if (picked != null && setup != null) {
                        submitted = true
                        onStart(picked.id, setup.durationDays, setup.requiredDays)
                    }
                },
                enabled = picked != null && uiState.canStartGoal,
                busy = uiState.starting
            )
        }
    }
}

@Composable
private fun SetupCard(setup: GoalSetup, onDuration: (Int) -> Unit, onRequired: (Int) -> Unit) {
    UnscrollCard(spacing = 12.dp) {
        SectionLabel(stringResource(R.string.group_goal_duration))
        PillChoice(
            options = listOf(
                ONE_WEEK to stringResource(R.string.group_goal_one_week),
                TWO_WEEKS to stringResource(R.string.group_goal_two_weeks)
            ),
            selected = setup.durationDays,
            onSelect = onDuration
        )
        SectionLabel(stringResource(R.string.group_goal_counts_at))
        Stepper(
            value = stringResource(R.string.group_goal_days_of, setup.requiredDays, setup.durationDays),
            lessDescription = stringResource(R.string.group_goal_fewer_days),
            moreDescription = stringResource(R.string.group_goal_more_days),
            canDecrease = setup.canFewer,
            canIncrease = setup.canMore,
            onDecrease = { onRequired(setup.fewer().requiredDays) },
            onIncrease = { onRequired(setup.more().requiredDays) }
        )
    }
}

/** The invite code on a dark card, with copy and share. */
@Composable
internal fun InviteCard(code: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    UnscrollCard(modifier, color = UnscrollColors.Ink, spacing = 10.dp) {
        SectionLabel(stringResource(R.string.group_invite_title), color = UnscrollColors.OnInkMuted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                code,
                style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 3.sp),
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            CircleIconButton(
                UnscrollIcons.Copy,
                stringResource(R.string.group_copy_code),
                onClick = { clipboard.setText(AnnotatedString(code)) },
                containerColor = UnscrollColors.InkSoft,
                contentColor = Color.White
            )
            CircleIconButton(
                UnscrollIcons.Share,
                stringResource(R.string.group_share),
                onClick = { shareInvite(context, code) },
                containerColor = UnscrollColors.Amber,
                contentColor = UnscrollColors.Ink
            )
        }
    }
}
