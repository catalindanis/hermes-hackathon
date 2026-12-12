package app.unscroll.data.remote.model

/** Something a friend did for the signed-in user, shown as a local notification. Never names the friend. */
sealed interface FriendNotice {
    val group: GroupRef

    /** The group a notice belongs to. [name] and [emoji] are null when the group could not be read. */
    data class GroupRef(val id: String, val name: String?, val emoji: String?)

    /** A friend sent the Encourage template [templateKey] (row [id] of `encouragements`). */
    data class Encouraged(val id: Long, override val group: GroupRef, val templateKey: String) : FriendNotice

    /** A friend reacted with [kind] to the user's own feed event [eventId]. */
    data class Reacted(val eventId: Long, override val group: GroupRef, val kind: ReactionKind) : FriendNotice
}
