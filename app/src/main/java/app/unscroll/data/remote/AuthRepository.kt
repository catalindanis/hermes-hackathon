package app.unscroll.data.remote

import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Anonymous sign-in. The session is saved by supabase-kt's session manager, so a relaunch reuses the same user. */
class AuthRepository(
    private val provider: SupabaseProvider,
    /** How long to wait for supabase-kt to load (and refresh) the stored session. */
    private val initWait: Duration = DEFAULT_INIT_WAIT,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val mutex = Mutex()

    /**
     * Returns the signed-in user's id. Main-safe. Signs in anonymously only when **no session is stored**, and never
     * twice at the same time. An anonymous user can't be recovered, so a stored session that isn't usable right now
     * (its refresh failed, or it is still loading) fails with [RemoteError.Kind.NETWORK] instead of being replaced
     * by a new user. supabase-kt keeps retrying the refresh, so a later call succeeds.
     */
    suspend fun ensureSignedIn(): Result<String> {
        val client = provider.client ?: return Result.failure(RemoteError(RemoteError.Kind.OFFLINE))
        return withContext(ioDispatcher) {
            mutex.withLock {
                remoteCall {
                    val auth = client.auth
                    // Bounded: on Android, backgrounding the app resets the status to Initializing until the next
                    // ON_START, and a caller from a service must not wait for that.
                    withTimeoutOrNull(initWait) { auth.awaitInitialization() }
                    auth.userId() ?: if (auth.sessionManager.loadSession() == null) {
                        auth.signInAnonymously()
                        auth.userId() ?: throw RemoteError(RemoteError.Kind.AUTH)
                    } else {
                        throw RemoteError(RemoteError.Kind.NETWORK)
                    }
                }
            }
        }
    }

    /** The current user's id without any network call, or null when signed out or offline. Builds the client. */
    fun currentUserId(): String? = provider.client?.auth?.userId()

    private fun Auth.userId(): String? = (sessionStatus.value as? SessionStatus.Authenticated)?.session?.user?.id

    private companion object {
        val DEFAULT_INIT_WAIT = 5.seconds
    }
}
