package app.unscroll.data.remote

import app.unscroll.data.remote.dto.CreateGroupArgs
import app.unscroll.data.remote.dto.GroupDto
import app.unscroll.data.remote.dto.GroupMemberDto
import app.unscroll.data.remote.dto.JoinGroupArgs
import app.unscroll.data.remote.dto.LeaveGroupArgs
import app.unscroll.data.remote.dto.ProfileNameDto
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.model.Member
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc

/**
 * Groups through the RPCs of `0003_group_rpcs.sql` and the member-only tables. Every call returns a [Result] whose
 * failure is a [RemoteError]: for example `group_full` is [RemoteError.Kind.GROUP_FULL] and `invalid_code` is
 * [RemoteError.Kind.INVALID_CODE], both with a friendly message.
 */
class GroupRepository(provider: SupabaseProvider, auth: AuthRepository) {
    private val remote = RemoteSession(provider, auth)

    /** Creates a group with the caller as its first member. The server trims and checks [name] and [emoji]. */
    suspend fun createGroup(name: String, emoji: String?): Result<Group> = remote.run { client, _ ->
        client.postgrest.rpc("create_group", CreateGroupArgs(name, emoji)).decodeAs<GroupDto>().toDomain()
    }

    /** Joins by invite code (any case, spaces ignored) and returns the group's id. Joining twice is not an error. */
    suspend fun joinGroup(code: String): Result<String> = remote.run { client, _ ->
        client.postgrest.rpc("join_group", JoinGroupArgs(code)).decodeAs<String>()
    }

    /** Leaves the group. The server deletes it when nobody is left. Leaving a group you are not in does nothing. */
    suspend fun leaveGroup(groupId: String): Result<Unit> = remote.run { client, _ ->
        client.postgrest.rpc("leave_group", LeaveGroupArgs(groupId))
        Unit
    }

    /** The groups the caller is in, newest first (row level security only returns the caller's own). */
    suspend fun myGroups(): Result<List<Group>> = remote.run { client, _ ->
        client.postgrest.from("groups")
            .select { order("created_at", Order.DESCENDING) }
            .decodeList<GroupDto>()
            .map { it.toDomain() }
    }

    /** The members of [groupId], oldest first, with their display names (null until a person sets one). */
    suspend fun members(groupId: String): Result<List<Member>> = remote.run { client, userId ->
        val rows = client.postgrest.from("group_members")
            .select {
                filter { eq("group_id", groupId) }
                order("joined_at", Order.ASCENDING)
            }
            .decodeList<GroupMemberDto>()
        // group_members and profiles both point at auth.users, so there is no join to embed: ask for the names.
        val names = if (rows.isEmpty()) {
            emptyList()
        } else {
            client.postgrest.from("profiles")
                .select { filter { isIn("id", rows.map { it.userId }) } }
                .decodeList<ProfileNameDto>()
        }
        rows.toMembers(names, userId)
    }
}
