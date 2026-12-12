package app.unscroll.notifications

import androidx.annotation.StringRes
import app.unscroll.R
import app.unscroll.data.remote.model.FriendNotice
import app.unscroll.data.remote.model.ReactionKind

/** A string resource and its arguments, so the text can be checked without Android resources. */
data class Text(@StringRes val res: Int, val args: List<Any> = emptyList())

/** What a friend notification says. The title is the group; the body never names the friend. */
data class FriendMessage(val title: Text, val body: Text)

/** Turns a [FriendNotice] into its friendly text. */
object FriendMessages {
    fun of(notice: FriendNotice): FriendMessage = FriendMessage(title(notice.group), body(notice))

    private fun title(group: FriendNotice.GroupRef): Text = when {
        group.name == null -> Text(R.string.friends_title_unknown_group)
        group.emoji.isNullOrBlank() -> Text(R.string.friends_title_group, listOf(group.name))
        else -> Text(R.string.friends_title_group_emoji, listOf(group.emoji, group.name))
    }

    private fun body(notice: FriendNotice): Text = when (notice) {
        is FriendNotice.Encouraged ->
            EncouragementTemplate.fromKey(notice.templateKey)
                ?.let { Text(R.string.friends_encouraged, listOf(Text(it.text))) }
                ?: Text(R.string.friends_encouraged_generic)
        is FriendNotice.Reacted -> Text(R.string.friends_reacted, listOf(Text(reactionLabel(notice.kind))))
    }

    @StringRes
    fun reactionLabel(kind: ReactionKind): Int = when (kind) {
        ReactionKind.CLAP -> R.string.reaction_clap
        ReactionKind.FIRE -> R.string.reaction_fire
        ReactionKind.STRONG -> R.string.reaction_strong
    }
}
