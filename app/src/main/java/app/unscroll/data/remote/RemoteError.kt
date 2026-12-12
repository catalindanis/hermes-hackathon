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
        UNKNOWN(R.string.error_remote_unknown)
    }

    @get:StringRes
    val messageRes: Int get() = kind.messageRes
}

private const val HTTP_UNAUTHORIZED = 401

/** Maps an exception thrown by supabase-kt, Ktor or the network stack to a [RemoteError]. */
fun Throwable.toRemoteError(): RemoteError = when (this) {
    is RemoteError -> this
    is AuthRestException -> RemoteError(RemoteError.Kind.AUTH, this)
    // A 403 from PostgREST is an RLS refusal, not a sign-in problem, so it stays SERVER.
    is RestException ->
        if (statusCode == HTTP_UNAUTHORIZED) {
            RemoteError(RemoteError.Kind.AUTH, this)
        } else {
            RemoteError(RemoteError.Kind.SERVER, this)
        }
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
