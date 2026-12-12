package app.unscroll.data.remote

import app.unscroll.engine.time.Clock
import app.unscroll.engine.time.SystemClock
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlin.coroutines.cancellation.CancellationException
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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** The real time, never demo time: it is compared with the access token's expiry. */
    private val clock: Clock = SystemClock()
) {
    private val mutex = Mutex()

    /**
     * Returns the signed-in user's id. Main-safe. Signs in anonymously only when **no session is stored**, and never
     * twice at the same time. An anonymous user can't be recovered, so a stored session that isn't usable right now
     * (its refresh failed, or it is still loading) fails with [RemoteError.Kind.NETWORK] instead of being replaced
     * by a new user. supabase-kt keeps retrying the refresh, so a later call succeeds.
     *
     * An access token that has expired, or is about to, is refreshed here: supabase-kt's own timer stands still
     * while the phone sleeps, and nothing else refreshes it on the way back.
     */
    suspend fun ensureSignedIn(): Result<String> {
        val client = provider.client ?: return Result.failure(RemoteError(RemoteError.Kind.OFFLINE))
        return withContext(ioDispatcher) {
            mutex.withLock {
                remoteCall {
                    val auth = client.auth
                    // Bounded: a caller from a service must not wait for a session that never finishes loading.
                    withTimeoutOrNull(initWait) { auth.awaitInitialization() }
                    auth.refreshIfExpiring()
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

    private suspend fun Auth.refreshIfExpiring() {
        val expiresAt = currentSessionOrNull()?.expiresAt ?: return
        if (expiresAt.toEpochMilliseconds() - clock.now().toEpochMilli() > EXPIRY_MARGIN.inWholeMilliseconds) return
        try {
            refreshCurrentSession()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // NETWORK, so callers try again later. The stored session stays.
            throw RemoteError(RemoteError.Kind.NETWORK, e)
        }
    }

    private fun Auth.userId(): String? = (sessionStatus.value as? SessionStatus.Authenticated)?.session?.user?.id

    private companion object {
        val DEFAULT_INIT_WAIT = 5.seconds
        val EXPIRY_MARGIN = 60.seconds
    }
}
