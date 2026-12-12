package app.unscroll.ui.groups

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.model.Member
import app.unscroll.data.remote.model.ReactionKind
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.CircleIconButton
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.MinTouch
import app.unscroll.ui.components.ScreenTitle
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.TabBarClearance
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.feed.FeedArg
import app.unscroll.ui.feed.FeedLine
import app.unscroll.ui.feed.FeedRenderers
import app.unscroll.ui.feed.FeedUiState
import app.unscroll.ui.onboarding.appName
import app.unscroll.ui.quests.catalogString
import app.unscroll.ui.theme.UnscrollColors
import java.text.NumberFormat

/** What the group home can do. */
class GroupHomeActions(
    val onRetry: () -> Unit,
    val onAddGoal: () -> Unit,
    val onAddGroup: () -> Unit,
    val onSwitchGroup: (String) -> Unit,
    val onToggleReaction: (FeedItem, ReactionKind) -> Unit,
    val onEncourage: (String) -> Unit,
    val onHideName: (Boolean) -> Unit
)

/**
 * A group: its shared goals, its members, "Hide my name today" and the bot feed. [groups] lists the person's
 * groups for the switcher; [onBack] is null when this is the Group tab itself.
 */
@Composable
fun GroupHomeScreen(
    detail: GroupDetailUiState,
    feed: FeedUiState,
    groups: List<Group>,
    maxMembers: Int,
    actions: GroupHomeActions,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize()) {
        if (onBack != null) BackBar(onBack)
        val group = detail.group
        if (detail.isLoading) {
            LoadingScreen()
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (groups.size > 1) GroupSwitcher(groups, group?.id, actions)
            if (group == null) {
                detail.loadError?.let { ErrorMessage(it, onRetry = actions.onRetry) }
                return@Column
            }
            Header(group, detail.members.size, maxMembers, onShare = { shareInvite(context, group.inviteCode) })
            detail.loadError?.let { ErrorMessage(it, onRetry = actions.onRetry) }
            detail.goals.forEach { GoalCard(it) }
            if (detail.goals.isEmpty()) StatusText(stringResource(R.string.group_no_goals))
            if (detail.canStartGoal) {
                SecondaryButton(
                    stringResource(R.string.group_add_goal),
                    actions.onAddGoal,
                    icon = UnscrollIcons.Plus,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Members(detail.members)
            UnscrollCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                SwitchRow(
                    title = stringResource(R.string.group_hide_name),
                    subtitle = stringResource(R.string.group_hide_name_body),
                    checked = feed.hideNameToday,
                    onCheckedChange = actions.onHideName,
                    icon = UnscrollIcons.EyeOff
                )
            }
            if (feed.hideNameFailed) StatusText(stringResource(R.string.group_hide_name_failed))
            Feed(feed, detail.members, actions)
            if (groups.size <= 1) {
                SecondaryButton(stringResource(R.string.group_add_group), actions.onAddGroup, Modifier.fillMaxWidth())
            }
            if (onBack == null) Spacer(Modifier.height(TabBarClearance))
        }
    }
}

@Composable
private fun GroupSwitcher(groups: List<Group>, selectedId: String?, actions: GroupHomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.group_switch))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            groups.forEach { group ->
                val chosen = group.id == selectedId
                Surface(
                    selected = chosen,
                    onClick = { actions.onSwitchGroup(group.id) },
                    shape = CircleShape,
                    color = if (chosen) UnscrollColors.AmberSoft else Color.White,
                    border = BorderStroke(2.dp, if (chosen) UnscrollColors.Ink else UnscrollColors.OutlineSoft)
                ) {
                    Row(
                        Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GroupIcon(group.emoji, size = 32.dp)
                        Text(group.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    }
                }
            }
            CircleIconButton(
                UnscrollIcons.Plus,
                stringResource(R.string.group_add_group),
                actions.onAddGroup,
                border = true
            )
        }
    }
}

@Composable
private fun Header(group: Group, members: Int, maxMembers: Int, onShare: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GroupIcon(group.emoji)
        Column(Modifier.weight(1f)) {
            ScreenTitle(group.name, style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.group_header_members, members, maxMembers, group.inviteCode),
                style = MaterialTheme.typography.bodySmall,
                color = UnscrollColors.Label
            )
        }
        CircleIconButton(UnscrollIcons.Share, stringResource(R.string.group_share), onShare, border = true)
    }
}

/** A shared goal on a dark card: one block per good day needed, filled as the group gets them. */
@Composable
private fun GoalCard(goal: GoalItem) {
    UnscrollCard(color = UnscrollColors.Ink, shape = RoundedCornerShape(26.dp), padding = PaddingValues(20.dp)) {
        SectionLabel(stringResource(R.string.group_shared_goal), color = UnscrollColors.OnInkMuted)
        Text(catalogString(goal.titleKey), style = MaterialTheme.typography.headlineSmall, color = Color.White)
        goal.threshold?.let {
            Text(thresholdText(it), style = MaterialTheme.typography.bodySmall, color = UnscrollColors.OnInkMuted)
        }
        val progress = stringResource(R.string.group_goal_days_needed, goal.daysDone, goal.daysNeeded)
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = progress },
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(goal.daysNeeded) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .background(
                            if (index < goal.daysDone) UnscrollColors.Teal else UnscrollColors.InkSoft,
                            RoundedCornerShape(8.dp)
                        )
                )
            }
        }
        Text(
            when {
                goal.reached -> stringResource(R.string.group_goal_reached)
                goal.hasEnded -> stringResource(R.string.group_goal_ended)
                else -> stringResource(R.string.group_goal_day, goal.dayNumber, goal.durationDays) + " · " + progress
            },
            style = MaterialTheme.typography.titleSmall,
            color = UnscrollColors.AmberOnInk
        )
    }
}

@Composable
private fun Members(members: List<Member>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.group_members))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            members.forEach { member ->
                val name = memberName(member)
                val (avatar, short) = splitName(member.displayName)
                val description = name
                Column(
                    Modifier.width(56.dp).semantics(mergeDescendants = true) { contentDescription = description },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        Modifier
                            .size(MinTouch)
                            .background(if (member.isMe) UnscrollColors.AmberSoft else Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(avatar, style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        if (member.isMe) stringResource(R.string.group_member_me) else short.ifBlank { name },
                        style = MaterialTheme.typography.labelSmall,
                        color = UnscrollColors.Body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun Feed(feed: FeedUiState, members: List<Member>, actions: GroupHomeActions) {
    val names = members.associate { it.userId to memberName(it, withYou = false) }
    val others = members.filterNot { it.isMe }.map { it.userId }.toSet()
    SectionLabel(stringResource(R.string.group_feed))
    feed.loadError?.let { ErrorMessage(it, onRetry = actions.onRetry) }
    feed.actionError?.let { ErrorMessage(it) }
    val lines = feed.items.mapNotNull { item -> FeedRenderers.render(item, names)?.let { item to it } }
    if (lines.isEmpty() && !feed.isLoading) StatusText(stringResource(R.string.group_feed_empty))
    lines.forEach { (item, line) ->
        val actor = item.actorId?.takeIf { it in others }
        FeedCard(
            item,
            line,
            encourageTo = actor,
            encouraged = actor != null && actor in feed.encouraged,
            actions = actions
        )
    }
}

@Composable
private fun FeedCard(
    item: FeedItem,
    line: FeedLine,
    encourageTo: String?,
    encouraged: Boolean,
    actions: GroupHomeActions
) {
    val color = when (item.type) {
        "group_progress", "goal_completed" -> UnscrollColors.AmberSoft
        "weekly_recap" -> UnscrollColors.TealSoft
        else -> Color.White
    }
    UnscrollCard(color = color, spacing = 12.dp) {
        Text(feedText(line), style = MaterialTheme.typography.bodyLarge, color = UnscrollColors.Ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReactionKind.entries.forEach { kind -> ReactionPill(item, kind, actions) }
            Spacer(Modifier.weight(1f))
            if (encourageTo != null) {
                val text = stringResource(if (encouraged) R.string.group_encouraged else R.string.group_encourage)
                Surface(
                    onClick = { actions.onEncourage(encourageTo) },
                    enabled = !encouraged,
                    shape = CircleShape,
                    color = if (encouraged) UnscrollColors.TealSoft else UnscrollColors.Ink,
                    contentColor = if (encouraged) UnscrollColors.TealText else Color.White,
                    modifier = Modifier.heightIn(min = MinTouch)
                ) {
                    Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(text, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionPill(item: FeedItem, kind: ReactionKind, actions: GroupHomeActions) {
    val mine = kind in item.reactions.mine
    val count = item.reactions.count(kind)
    val label = stringResource(reactionLabel(kind))
    val description = stringResource(
        if (mine) R.string.reaction_description_mine else R.string.reaction_description,
        label,
        count
    )
    Surface(
        onClick = { actions.onToggleReaction(item, kind) },
        shape = CircleShape,
        color = if (mine) UnscrollColors.AmberSoft else UnscrollColors.Cream,
        border = BorderStroke(2.dp, if (mine) UnscrollColors.Ink else UnscrollColors.OutlineSoft),
        modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = description }
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(reactionEmoji(kind), style = MaterialTheme.typography.titleSmall)
            if (count >
                0
            ) {
                Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = UnscrollColors.Ink)
            }
        }
    }
}

@Composable
private fun feedText(line: FeedLine): String {
    val args = line.args.map { arg ->
        when (arg) {
            is FeedArg.Plain -> arg.text
            is FeedArg.Key -> catalogString(arg.key)
            is FeedArg.Number -> arg.value.toString()
            is FeedArg.Hours -> NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(arg.value)
            FeedArg.Someone -> stringResource(R.string.feed_someone)
        }
    }
    return stringResource(line.template, *args.toTypedArray())
}

private fun reactionEmoji(kind: ReactionKind): String = when (kind) {
    ReactionKind.CLAP -> "👏"
    ReactionKind.FIRE -> "🔥"
    ReactionKind.STRONG -> "💪"
}

private fun reactionLabel(kind: ReactionKind): Int = when (kind) {
    ReactionKind.CLAP -> R.string.reaction_name_clap
    ReactionKind.FIRE -> R.string.reaction_name_fire
    ReactionKind.STRONG -> R.string.reaction_name_strong
}

@Composable
private fun memberName(member: Member, withYou: Boolean = true): String {
    val name = member.displayName ?: stringResource(R.string.group_member_unnamed)
    return if (member.isMe && withYou) stringResource(R.string.group_member_you, name) else name
}

/** "🦊 Ana" is the avatar 🦊 and the short name Ana. A name without an emoji uses its first letter. */
private fun splitName(displayName: String?): Pair<String, String> {
    val name = displayName?.trim().orEmpty()
    val space = name.indexOf(' ')
    val first = if (space > 0) name.substring(0, space) else ""
    return if (first.isNotEmpty() && first.none { it.isLetterOrDigit() }) {
        first to name.substring(space + 1)
    } else {
        name.take(1).uppercase() to name
    }
}

@Composable
internal fun thresholdText(threshold: GoalThreshold): String = when (threshold) {
    is GoalThreshold.AppMinutes ->
        stringResource(R.string.goal_threshold_app, appName(threshold.packageName), threshold.minutes)
    is GoalThreshold.CategoryMinutes ->
        stringResource(R.string.goal_threshold_category, threshold.category, threshold.minutes)
    is GoalThreshold.Curfew -> stringResource(R.string.goal_threshold_curfew, threshold.from, threshold.to)
    is GoalThreshold.LessThanLastWeek -> stringResource(R.string.goal_threshold_less, threshold.minutes)
}
