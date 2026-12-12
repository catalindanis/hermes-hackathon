package app.unscroll.data.remote.model

import java.time.Instant

/** A friend group the signed-in user belongs to. */
data class Group(val id: String, val name: String, val emoji: String?, val inviteCode: String, val createdAt: Instant)

/** A member of a group. [displayName] is null when the person has not set a name yet. */
data class Member(val userId: String, val displayName: String?, val joinedAt: Instant, val isMe: Boolean)
