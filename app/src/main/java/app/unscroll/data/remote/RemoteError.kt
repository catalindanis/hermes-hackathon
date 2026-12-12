package app.unscroll.data.remote

import androidx.annotation.StringRes
import app.unscroll.R
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * A failure at the Supabase boundary, with a friendly message for the UI: show it with
 * `stringResource(error.messageRes, *error.messageArgs.toTypedArray())`. Never carries user data.
 */
class RemoteError(val kind: Kind, cause: Throwable? = null, val messageArgs: List<Any> = emptyList()) :
    Exception(kind.name, cause) {
    enum class Kind(@StringRes val messageRes: Int) {
        /** No Supabase URL/key in this build: groups are unavailable, the rest of the app works. */
        OFFLINE(R.string.error_remote_offline),
        NETWORK(R.string.error_remote_network),
        AUTH(R.string.error_remote_auth),
        SERVER(R.string.error_remote_server),

        /** A display name that is empty or too long. Args: the maximum length. */
        INVALID_INPUT(R.string.error_remote_invalid_input),

        /** `group_full`: joining a group that already has the most members the config allows. */
        GROUP_FULL(R.string.error_remote_group_full),

        /** `invalid_code`: no group has this invite code. */
        INVALID_CODE(R.string.error_remote_invalid_code),

        /** `not_member`: the caller is not (or no longer) in the group. */
        NOT_MEMBER(R.string.error_remote_not_member),

        /** `too_many_goals`: the group already has `goals.maxActivePerGroup` active goals. */
        TOO_MANY_GOALS(R.string.error_remote_too_many_goals),

        /** `invalid_template`, `invalid_params`, `invalid_duration` or `invalid_required` when starting a goal. */
        INVALID_GOAL(R.string.error_remote_invalid_goal),

        /** `invalid_name` or `invalid_emoji` when creating a group. */
        INVALID_GROUP(R.string.error_remote_invalid_group),

        /** `invalid_plan` or `invalid_kind`: a plan or gift kind the server doesn't offer. */
        INVALID_PLUS(R.string.error_remote_invalid_plus),

        /** `own_code`: redeeming a gift code the person created. */
        OWN_CODE(R.string.error_remote_own_code),

        /** `already_redeemed`: the gift code was used before. */
        ALREADY_REDEEMED(R.string.error_remote_already_redeemed),

        /**
         * `invalid_code` when redeeming a gift code (`PlusRepository.redeemGift` turns [INVALID_CODE] into this one, because
         * that message talks about a group invite).
         */
        GIFT_NOT_FOUND(R.string.error_remote_gift_not_found),
        UNKNOWN(R.string.error_remote_unknown)
    }

    @get:StringRes
    val messageRes: Int get() = kind.messageRes
}

private const val HTTP_UNAUTHORIZED = 401

/**
 * The stable messages the SQL RPCs raise (SQLSTATE `P0001`, see `supabase/migrations/0003`, `0004` and `0005`) and the kind the
 * app shows for each. This is the one place to add a code. The caller's own mistakes (`invalid_day`, `invalid_week`,
 * `invalid_half_hours`) are not listed: they are bugs, not something to tell the person, so they stay SERVER.
 */
private val RPC_ERROR_KINDS: Map<String, RemoteError.Kind> = mapOf(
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
    "invalid_kind" to RemoteError.Kind.INVALID_PLUS,
    "own_code" to RemoteError.Kind.OWN_CODE,
    "already_redeemed" to RemoteError.Kind.ALREADY_REDEEMED
)

/** The kind for an RPC failure, or null when the exception does not carry one of the codes in [RPC_ERROR_KINDS]. */
private fun RestException.rpcKind(): RemoteError.Kind? =
    listOfNotNull(error, description).firstNotNullOfOrNull { RPC_ERROR_KINDS[it.trim()] }

/** Maps an exception thrown by supabase-kt, Ktor or the network stack to a [RemoteError]. */
fun Throwable.toRemoteError(): RemoteError = when (this) {
    is RemoteError -> this
    is AuthRestException -> RemoteError(RemoteError.Kind.AUTH, this)
    // A 403 from PostgREST is an RLS refusal, not a sign-in problem, so it stays SERVER.
    is RestException ->
        RemoteError(
            rpcKind() ?: if (statusCode == HTTP_UNAUTHORIZED) RemoteError.Kind.AUTH else RemoteError.Kind.SERVER,
            this
        )
    is HttpRequestException,
    is HttpRequestTimeoutException,
    is ConnectTimeoutException,
    is IOException
    -> RemoteError(RemoteError.Kind.NETWORK, this)
    else -> RemoteError(RemoteError.Kind.UNKNOWN, this)
}

/** Runs a remote [block] and turns any failure into `Result.failure(RemoteError)`. Cancellation still propagates. */
suspend fun <T> remoteCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e.toRemoteError())
}
