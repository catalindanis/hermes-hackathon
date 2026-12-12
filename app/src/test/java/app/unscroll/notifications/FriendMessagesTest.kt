package app.unscroll.notifications

import app.unscroll.R
import app.unscroll.data.remote.model.FriendNotice
import app.unscroll.data.remote.model.ReactionKind
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class FriendMessagesTest {
    private val group = FriendNotice.GroupRef("g1", "Night Owls", "🦉")

    @Test
    fun everyTemplateHasItsOwnText() {
        for (template in EncouragementTemplate.entries) {
            val message = FriendMessages.of(FriendNotice.Encouraged(1, group, template.key))

            assertEquals(Text(R.string.friends_encouraged, listOf(Text(template.text))), message.body)
        }
        assertEquals(EncouragementTemplate.entries.size, EncouragementTemplate.entries.map { it.text }.toSet().size)
    }

    @Test
    fun templateKeysAreValidServerKeys() {
        for (template in EncouragementTemplate.entries) {
            assertEquals(true, Regex("^[a-z0-9_]{1,40}$").matches(template.key), template.key)
            assertEquals(template, EncouragementTemplate.fromKey(template.key))
        }
    }

    @Test
    fun anUnknownTemplateGetsTheGenericText() {
        assertNull(EncouragementTemplate.fromKey("from_a_newer_app"))

        val message = FriendMessages.of(FriendNotice.Encouraged(1, group, "from_a_newer_app"))

        assertEquals(Text(R.string.friends_encouraged_generic), message.body)
    }

    @Test
    fun aReactionSaysWhichReaction() {
        for (kind in ReactionKind.entries) {
            val message = FriendMessages.of(FriendNotice.Reacted(5, group, kind))

            assertEquals(Text(R.string.friends_reacted, listOf(Text(FriendMessages.reactionLabel(kind)))), message.body)
        }
    }

    @Test
    fun theTitleIsTheGroupWithItsEmojiWhenThereIsOne() {
        val body = FriendNotice.Encouraged(1, group, "keep_going")

        assertEquals(
            Text(R.string.friends_title_group_emoji, listOf("🦉", "Night Owls")),
            FriendMessages.of(body).title
        )
        assertEquals(
            Text(R.string.friends_title_group, listOf("Night Owls")),
            FriendMessages.of(body.copy(group = group.copy(emoji = null))).title
        )
        assertEquals(
            Text(R.string.friends_title_unknown_group),
            FriendMessages.of(body.copy(group = FriendNotice.GroupRef("g1", null, null))).title
        )
    }
}
