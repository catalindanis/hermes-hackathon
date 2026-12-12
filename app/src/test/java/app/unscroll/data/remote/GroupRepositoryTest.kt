package app.unscroll.data.remote

import app.unscroll.R
import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.data.remote.model.Group
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

class GroupRepositoryTest {
    private val groupId = "aaaaaaaa-0000-4000-8000-000000000001"
    private val groupJson =
        """{"id":"$groupId","name":"Night Owls","emoji":"🦉","invite_code":"K7M2QX",""" +
            """"created_by":"${MockSupabase.USER_ID}","created_at":"2026-12-12T10:00:00.123456+00:00"}"""
    private val group = Group(groupId, "Night Owls", "🦉", "K7M2QX", Instant.parse("2026-12-12T10:00:00.123456Z"))

    private fun repository(remote: Remote) = GroupRepository(remote.provider, remote.auth)

    private fun errorKind(result: Result<*>): RemoteError.Kind = (result.exceptionOrNull() as RemoteError).kind

    @Test
    fun createGroupCallsTheRpcAndReturnsTheGroup() = runTest {
        val remote = Remote { json(groupJson) }

        val result = repository(remote).createGroup("Night Owls", "🦉")

        assertEquals(Result.success(group), result)
        val call = remote.backend.restCalls().single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals("/rest/v1/rpc/create_group", call.path)
        assertEquals(
            JsonObject(mapOf("name" to JsonPrimitive("Night Owls"), "emoji" to JsonPrimitive("🦉"))),
            call.bodyJson()
        )
    }

    @Test
    fun createGroupWithoutAnEmojiSendsNull() = runTest {
        val remote = Remote { json(groupJson.replace("\"🦉\"", "null")) }

        val created = repository(remote).createGroup("Night Owls", null).getOrThrow()

        assertNull(created.emoji)
        assertEquals(JsonNull, remote.backend.restCalls().single().bodyJson()["emoji"])
    }

    @Test
    fun createGroupMapsNameAndEmojiErrors() = runTest {
        for (code in listOf("invalid_name", "invalid_emoji")) {
            val remote = Remote { rpcError(code) }
            val error = repository(remote).createGroup(" ", null).exceptionOrNull() as RemoteError
            assertEquals(RemoteError.Kind.INVALID_GROUP, error.kind, code)
            assertEquals(R.string.error_remote_invalid_group, error.messageRes)
        }
    }

    @Test
    fun joinGroupReturnsTheGroupIdAndSendsTheCodeAsTyped() = runTest {
        val remote = Remote { json("\"$groupId\"") }

        val result = repository(remote).joinGroup(" k7m 2qx\n")

        assertEquals(Result.success(groupId), result)
        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/join_group", call.path)
        // The server ignores case and white space, so the app sends what the person typed.
        assertEquals(JsonObject(mapOf("code" to JsonPrimitive(" k7m 2qx\n"))), call.bodyJson())
    }

    @Test
    fun joinGroupMapsGroupFullAndInvalidCodeToFriendlyErrors() = runTest {
        val full = repository(Remote { rpcError("group_full") }).joinGroup("K7M2QX").exceptionOrNull() as RemoteError
        assertEquals(RemoteError.Kind.GROUP_FULL, full.kind)
        assertEquals(R.string.error_remote_group_full, full.messageRes)

        val unknown = repository(Remote { rpcError("invalid_code") }).joinGroup("NOPE").exceptionOrNull() as RemoteError
        assertEquals(RemoteError.Kind.INVALID_CODE, unknown.kind)
        assertEquals(R.string.error_remote_invalid_code, unknown.messageRes)
    }

    @Test
    fun leaveGroupCallsTheRpcWithTheGroupId() = runTest {
        val remote = Remote { respond("", HttpStatusCode.NoContent) }

        assertEquals(Result.success(Unit), repository(remote).leaveGroup(groupId))

        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/rpc/leave_group", call.path)
        assertEquals(JsonObject(mapOf("group_id" to JsonPrimitive(groupId))), call.bodyJson())
    }

    @Test
    fun myGroupsListsTheGroupsNewestFirst() = runTest {
        val remote = Remote { json("[$groupJson]") }

        assertEquals(Result.success(listOf(group)), repository(remote).myGroups())

        val call = remote.backend.restCalls().single()
        assertEquals("/rest/v1/groups", call.path)
        assertTrue(call.query.contains("order=created_at.desc"), "query=${call.query}")
    }

    @Test
    fun membersJoinsTheMemberRowsWithTheirProfileNames() = runTest {
        val other = "99999999-2222-4333-8444-555555555555"
        val third = "88888888-2222-4333-8444-555555555555"
        val remote = Remote { request ->
            when (request.url.encodedPath) {
                "/rest/v1/group_members" -> json(
                    """[{"group_id":"$groupId","user_id":"${MockSupabase.USER_ID}","joined_at":"2026-12-12T10:00:00+00:00"},
                        {"group_id":"$groupId","user_id":"$other","joined_at":"2026-12-12T11:30:00+00:00"},
                        {"group_id":"$groupId","user_id":"$third","joined_at":"2026-12-12T12:00:00+00:00"}]"""
                )
                "/rest/v1/profiles" -> json(
                    """[{"id":"${MockSupabase.USER_ID}","display_name":"Ana"},{"id":"$other","display_name":"  "}]"""
                )
                else -> json("[]")
            }
        }

        val members = repository(remote).members(groupId).getOrThrow()

        assertEquals(listOf("Ana", null, null), members.map { it.displayName })
        assertEquals(listOf(true, false, false), members.map { it.isMe })
        assertEquals(Instant.parse("2026-12-12T11:30:00Z"), members[1].joinedAt)
        val memberQuery = remote.backend.callsTo("/group_members").single().query
        assertTrue(memberQuery.contains("group_id=eq.$groupId"), "query=$memberQuery")
        assertTrue(memberQuery.contains("order=joined_at.asc"), "query=$memberQuery")
        val profileQuery = remote.backend.callsTo("/profiles").single().query
        assertTrue(profileQuery.contains(other) && profileQuery.contains(third), "query=$profileQuery")
    }

    @Test
    fun membersOfAnEmptyGroupDoesNotAskForProfiles() = runTest {
        val remote = Remote { json("[]") }

        assertEquals(Result.success(emptyList()), repository(remote).members(groupId))

        assertTrue(remote.backend.callsTo("/profiles").isEmpty())
    }

    @Test
    fun notMemberAndServerFailuresAreMapped() = runTest {
        assertEquals(
            RemoteError.Kind.NOT_MEMBER,
            errorKind(repository(Remote { rpcError("not_member") }).leaveGroup(groupId))
        )
        val serverDown = Remote { json("""{"code":"XX000","message":"boom"}""", HttpStatusCode.InternalServerError) }
        assertEquals(RemoteError.Kind.SERVER, errorKind(repository(serverDown).myGroups()))
    }

    @Test
    fun offlineRepositoryFailsWithoutCrashing() = runTest {
        val provider = SupabaseProvider(url = "", anonKey = "")
        val repository = GroupRepository(provider, AuthRepository(provider))

        val results = listOf(
            repository.createGroup("x", null),
            repository.joinGroup("x"),
            repository.leaveGroup("x"),
            repository.myGroups(),
            repository.members("x")
        )

        for (result in results) assertEquals(RemoteError.Kind.OFFLINE, errorKind(result))
    }
}
