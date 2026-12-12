package app.unscroll.data.remote

import app.unscroll.R
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import java.net.UnknownHostException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RemoteErrorTest {
    @Test
    fun networkFailuresMapToNetwork() {
        assertEquals(RemoteError.Kind.NETWORK, UnknownHostException("x").toRemoteError().kind)
        assertEquals(RemoteError.Kind.NETWORK, IOException("x").toRemoteError().kind)
        assertEquals(RemoteError.Kind.NETWORK, HttpRequestTimeoutException("https://x", 1000).toRemoteError().kind)
    }

    @Test
    fun authFailuresMapToAuth() {
        assertEquals(
            RemoteError.Kind.AUTH,
            AuthRestException("anonymous_provider_disabled", "off", 422).toRemoteError().kind
        )
        assertEquals(RemoteError.Kind.AUTH, RestException("denied", "no", 401, "GET /x").toRemoteError().kind)
    }

    @Test
    fun otherRestFailuresMapToServer() {
        // An RLS refusal is not a sign-in problem.
        assertEquals(RemoteError.Kind.SERVER, RestException("denied", "no", 403, "GET /x").toRemoteError().kind)
        assertEquals(RemoteError.Kind.SERVER, RestException("boom", null, 500, "GET /x").toRemoteError().kind)
        assertEquals(RemoteError.Kind.SERVER, RestException("bad", null, 400, "GET /x").toRemoteError().kind)
    }

    @Test
    fun anythingElseMapsToUnknownAndKeepsTheCause() {
        val cause = IllegalStateException("x")
        val error = cause.toRemoteError()
        assertEquals(RemoteError.Kind.UNKNOWN, error.kind)
        assertSame(cause, error.cause)
    }

    @Test
    fun aRemoteErrorIsKeptAsIs() {
        val error = RemoteError(RemoteError.Kind.OFFLINE)
        assertSame(error, error.toRemoteError())
    }

    @Test
    fun everyKindHasAFriendlyMessage() {
        assertEquals(R.string.error_remote_network, RemoteError(RemoteError.Kind.NETWORK).messageRes)
        assertEquals(R.string.error_remote_offline, RemoteError(RemoteError.Kind.OFFLINE).messageRes)
        assertEquals(RemoteError.Kind.entries.size, RemoteError.Kind.entries.map { it.messageRes }.toSet().size)
    }

    @Test
    fun remoteCallWrapsFailuresInAResult() = runTest {
        val result = remoteCall<Unit> { throw IOException("down") }
        val error = result.exceptionOrNull()
        assertTrue(error is RemoteError)
        assertEquals(RemoteError.Kind.NETWORK, error.kind)
        assertEquals(Result.success(3), remoteCall { 3 })
    }

    @Test
    fun remoteCallLetsCancellationThrough() = runTest {
        assertFailsWith<CancellationException> { remoteCall<Unit> { throw CancellationException("stop") } }
    }
}
