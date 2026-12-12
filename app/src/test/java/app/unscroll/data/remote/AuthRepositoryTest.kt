package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import app.unscroll.engine.time.FakeClock
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.http.HttpStatusCode
import java.io.IOException
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Test

class AuthRepositoryTest {
    @Test
    fun offlineWhenUrlOrKeyIsEmpty() = runTest {
        for ((url, key) in listOf("" to "key", "https://x.supabase.co" to "", "" to "")) {
            val provider = SupabaseProvider(url = url, anonKey = key)
            assertNull(provider.client)
            val error = AuthRepository(provider).ensureSignedIn().exceptionOrNull() as RemoteError
            assertEquals(RemoteError.Kind.OFFLINE, error.kind)
        }
    }

    @Test
    fun concurrentCallsSignInOnlyOnce() = runTest {
        val backend = MockSupabase()
        val auth = AuthRepository(backend.provider())

        val ids = List(5) { async { auth.ensureSignedIn() } }.awaitAll()

        assertEquals(List(5) { Result.success(MockSupabase.USER_ID) }, ids)
        assertEquals(1, backend.signUps)
    }

    @Test
    fun aStoredSessionIsReusedAfterRestart() = runTest {
        val backend = MockSupabase()
        AuthRepository(backend.provider()).ensureSignedIn().getOrThrow()

        // A new client (an app restart) with the same session storage.
        val restarted = AuthRepository(backend.provider())
        assertEquals(Result.success(MockSupabase.USER_ID), restarted.ensureSignedIn())
        assertEquals(1, backend.signUps)
    }

    @Test
    fun disabledAnonymousSignInIsAnAuthError() = runTest {
        val backend =
            MockSupabase(signUpHandler = {
                json(
                    """{"code":422,"error_code":"anonymous_provider_disabled","msg":"Anonymous sign-ins are disabled"}""",
                    HttpStatusCode.UnprocessableEntity
                )
            })

        val error = AuthRepository(backend.provider()).ensureSignedIn().exceptionOrNull() as RemoteError

        assertEquals(RemoteError.Kind.AUTH, error.kind)
    }

    @Test
    fun aStoredSessionThatCannotRefreshIsNeverReplacedByANewUser() = runTest {
        // Yesterday's session: the access token expired, so supabase-kt must refresh it first.
        val stored = MemorySessionManager()
        stored.saveSession(Json { ignoreUnknownKeys = true }.decodeFromString<UserSession>(EXPIRED_SESSION_JSON))
        val backend =
            MockSupabase(sessionManager = stored, restHandler = { request ->
                if (request.url.encodedPath == "/auth/v1/token") {
                    json("""{"code":503,"msg":"unavailable"}""", HttpStatusCode.ServiceUnavailable)
                } else {
                    json("[]")
                }
            })

        val result = AuthRepository(backend.provider()).ensureSignedIn()

        assertTrue(backend.requests.any { it.path == "/auth/v1/token" }, "a refresh was attempted")
        assertEquals(0, backend.signUps, "no second anonymous user")
        assertEquals(RemoteError.Kind.NETWORK, (result.exceptionOrNull() as? RemoteError)?.kind, "result=$result")
        assertNotNull(stored.loadSession(), "the stored user must be kept")
    }

    @Test
    fun noNetworkIsANetworkErrorAndALaterCallRecovers() = runTest {
        var online = false
        val backend =
            MockSupabase(signUpHandler = { if (online) json(MockSupabase.SESSION_JSON) else throw IOException("down") })
        val auth = AuthRepository(backend.provider())

        assertEquals(RemoteError.Kind.NETWORK, (auth.ensureSignedIn().exceptionOrNull() as RemoteError).kind)
        online = true
        assertEquals(Result.success(MockSupabase.USER_ID), auth.ensureSignedIn())
    }

    @Test
    fun aTokenThatExpiredWhileThePhoneSleptIsRefreshed() = runTest {
        val backend = MockSupabase(restHandler = { json(MockSupabase.SESSION_JSON) })
        val clock = FakeClock(Instant.EPOCH)
        val auth = AuthRepository(backend.provider(), clock = clock)
        auth.ensureSignedIn().getOrThrow()
        auth.ensureSignedIn().getOrThrow()
        assertEquals(0, backend.refreshes(), "a fresh token is left alone")

        clock.set(Instant.parse("2100-01-01T00:00:00Z"))

        assertEquals(Result.success(MockSupabase.USER_ID), auth.ensureSignedIn())
        assertEquals(1, backend.refreshes())
    }

    @Test
    fun anExpiredTokenThatCannotBeRefreshedIsANetworkError() = runTest {
        val backend =
            MockSupabase(restHandler = {
                json("""{"code":503,"msg":"unavailable"}""", HttpStatusCode.ServiceUnavailable)
            })
        val clock = FakeClock(Instant.EPOCH)
        val auth = AuthRepository(backend.provider(), clock = clock)
        auth.ensureSignedIn().getOrThrow()

        clock.set(Instant.parse("2100-01-01T00:00:00Z"))
        val error = auth.ensureSignedIn().exceptionOrNull() as? RemoteError

        assertEquals(RemoteError.Kind.NETWORK, error?.kind)
        assertEquals(1, backend.signUps, "no second anonymous user")
    }

    private fun MockSupabase.refreshes() = requests.count { it.path == "/auth/v1/token" }

    private companion object {
        val EXPIRED_SESSION_JSON =
            """
            {"access_token":"old","token_type":"bearer","expires_in":3600,"expiresAt":"2020-01-01T00:00:00Z","refresh_token":"refresh",
             "user":{"id":"${MockSupabase.USER_ID}","aud":"authenticated","role":"authenticated","is_anonymous":true}}
            """.trimIndent()
    }
}
