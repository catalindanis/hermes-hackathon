package app.unscroll.ui.groups

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.data.remote.RemoteError
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.nav.Routes
import app.unscroll.ui.theme.UnscrollColors

/** How a group emoji is drawn: one of the handoff's icons on its colour. */
internal class GroupLook(val icon: ImageVector, val background: Color, val tint: Color, @StringRes val label: Int)

/** The look of each emoji in [GROUP_EMOJIS]. A group with another emoji shows the emoji itself. */
internal val GROUP_LOOKS: Map<String, GroupLook> = mapOf(
    "🦉" to GroupLook(UnscrollIcons.Owl, UnscrollColors.Ink, Color.White, R.string.group_icon_owl),
    "🌙" to GroupLook(UnscrollIcons.Moon, Color(0xFF2448B8), Color.White, R.string.group_icon_moon),
    "☀️" to GroupLook(UnscrollIcons.Sun, UnscrollColors.Amber, UnscrollColors.Ink, R.string.group_icon_sun),
    "🌱" to GroupLook(UnscrollIcons.Leaf, UnscrollColors.Teal, Color.White, R.string.group_icon_leaf),
    "⚡" to GroupLook(UnscrollIcons.Bolt, UnscrollColors.Coral, UnscrollColors.Ink, R.string.group_icon_bolt),
    "⭐" to GroupLook(UnscrollIcons.Star, UnscrollColors.BlueSoft, UnscrollColors.Ink, R.string.group_icon_star)
)

/** The group's round icon. Decorative: the group's name is always next to it. */
@Composable
internal fun GroupIcon(emoji: String?, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val look = emoji?.let(GROUP_LOOKS::get)
    Box(
        modifier.size(size).background(look?.background ?: UnscrollColors.AmberSoft, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (look != null) {
            Icon(look.icon, null, Modifier.size(size / 2), tint = look.tint)
        } else {
            Text(emoji.orEmpty(), style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** The six round icon buttons for a new group. */
@Composable
internal fun GroupIconPicker(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GROUP_EMOJIS.forEach { emoji ->
            val chosen = emoji == selected
            val label = GROUP_LOOKS[emoji]?.label?.let { stringResource(it) } ?: emoji
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .then(if (chosen) Modifier.border(3.dp, UnscrollColors.AmberPale, CircleShape) else Modifier)
                    .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(emoji) })
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) {
                GroupIcon(emoji, size = if (chosen) 40.dp else 46.dp)
            }
        }
    }
}

/** The person's own emoji, asked once together with their name. */
@Composable
internal fun PersonEmojiPicker(selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.profile_emoji_label), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PERSON_EMOJIS.forEach { emoji ->
                val chosen = emoji == selected
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (chosen) UnscrollColors.AmberSoft else Color.Transparent)
                        .then(if (chosen) Modifier.border(2.dp, UnscrollColors.Ink, CircleShape) else Modifier)
                        .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(emoji) }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** The friendly message of a failure, with a retry button when [onRetry] is given. */
@Composable
internal fun ErrorMessage(error: RemoteError, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusText(stringResource(error.messageRes, *error.messageArgs.toTypedArray()))
        if (onRetry != null) SecondaryButton(stringResource(R.string.groups_retry), onRetry)
    }
}

/** Opens the share sheet with the invite link and code. */
internal fun shareInvite(context: Context, code: String) {
    val message = context.getString(R.string.group_share_text, "unscroll://${Routes.join(code)}", code)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.group_share)))
}
