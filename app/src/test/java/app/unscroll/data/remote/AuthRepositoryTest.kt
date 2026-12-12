package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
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
    fun noNetworkIsANetworkErrorAndALaterCallRecovers() = runTest {
        var online = false
        val backend =
            MockSupabase(signUpHandler = { if (online) json(MockSupabase.SESSION_JSON) else throw IOException("down") })
        val auth = AuthRepository(backend.provider())

        assertEquals(RemoteError.Kind.NETWORK, (auth.ensureSignedIn().exceptionOrNull() as RemoteError).kind)
        online = true
        assertEquals(Result.success(MockSupabase.USER_ID), auth.ensureSignedIn())
    }
}
