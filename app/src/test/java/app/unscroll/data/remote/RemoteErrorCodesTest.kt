package app.unscroll.data.remote

import app.unscroll.R
import io.github.jan.supabase.exceptions.RestException
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Test

/** The stable P0001 messages of the SQL RPCs -> [RemoteError.Kind]. */
class RemoteErrorCodesTest {
    private fun kindOf(code: String, status: Int = 400): RemoteError.Kind =
        RestException(code, null, status, "POST /rest/v1/rpc/x").toRemoteError().kind

    @Test
    fun everyDocumentedCodeMapsToItsKind() {
        val expected = mapOf(
            "not_authenticated" to RemoteError.Kind.AUTH,
            "group_full" to RemoteError.Kind.GROUP_FULL,
            "invalid_code" to RemoteError.Kind.INVALID_CODE,
            "not_member" to RemoteError.Kind.NOT_MEMBER,
            "too_many_goals" to RemoteError.Kind.TOO_MANY_GOALS,
            "invalid_template" to RemoteError.Kind.INVALID_GOAL,
            "invalid_params" to RemoteError.Kind.INVALID_GOAL,
            "invalid_duration" to RemoteError.Kind.INVALID_GOAL,
            "invalid_required" to RemoteError.Kind.INVALID_GOAL,
            "invalid_name" to RemoteError.Kind.INVALID_GROUP,
            "invalid_emoji" to RemoteError.Kind.INVALID_GROUP,
            "invalid_plan" to RemoteError.Kind.INVALID_PLUS,
            "own_code" to RemoteError.Kind.OWN_CODE,
            "already_invited" to RemoteError.Kind.ALREADY_INVITED
        )

        for ((code, kind) in expected) assertEquals(kind, kindOf(code), code)
    }

    @Test
    fun theCodeCanBeInTheDescriptionToo() {
        val error = RestException("Bad Request", "group_full", 400, "POST /rest/v1/rpc/join_group").toRemoteError()

        assertEquals(RemoteError.Kind.GROUP_FULL, error.kind)
    }

    @Test
    fun callerMistakesAndUnknownCodesStayServerErrors() {
        // The gift codes of 0005 are gone: their errors are unknown to this app.
        for (code in listOf(
            "invalid_day",
            "invalid_week",
            "invalid_half_hours",
            "invalid_kind",
            "already_redeemed",
            "something_new",
            ""
        )) {
            assertEquals(RemoteError.Kind.SERVER, kindOf(code), code)
        }
    }

    @Test
    fun aCodeWinsOverTheStatusButOtherFailuresKeepTheirKind() {
        assertEquals(RemoteError.Kind.GROUP_FULL, kindOf("group_full", status = 409))
        assertEquals(RemoteError.Kind.AUTH, kindOf("JWT expired", status = 401))
        assertEquals(RemoteError.Kind.SERVER, kindOf("permission denied", status = 403))
    }

    @Test
    fun theFriendlyMessagesAreTheOnesTheUiNeeds() {
        assertEquals(R.string.error_remote_group_full, RemoteError(RemoteError.Kind.GROUP_FULL).messageRes)
        assertEquals(R.string.error_remote_invalid_code, RemoteError(RemoteError.Kind.INVALID_CODE).messageRes)
        assertEquals(R.string.error_remote_not_member, RemoteError(RemoteError.Kind.NOT_MEMBER).messageRes)
        assertEquals(R.string.error_remote_too_many_goals, RemoteError(RemoteError.Kind.TOO_MANY_GOALS).messageRes)
        assertEquals(R.string.error_remote_invalid_goal, RemoteError(RemoteError.Kind.INVALID_GOAL).messageRes)
        assertEquals(R.string.error_remote_invalid_group, RemoteError(RemoteError.Kind.INVALID_GROUP).messageRes)
        assertEquals(R.string.error_remote_invalid_plus, RemoteError(RemoteError.Kind.INVALID_PLUS).messageRes)
        assertEquals(R.string.error_remote_own_code, RemoteError(RemoteError.Kind.OWN_CODE).messageRes)
        assertEquals(R.string.error_remote_already_invited, RemoteError(RemoteError.Kind.ALREADY_INVITED).messageRes)
        assertEquals(R.string.error_remote_invite_not_found, RemoteError(RemoteError.Kind.INVITE_NOT_FOUND).messageRes)
        assertNotEquals(
            RemoteError(RemoteError.Kind.GROUP_FULL).messageRes,
            RemoteError(RemoteError.Kind.INVALID_CODE).messageRes
        )
    }
}
