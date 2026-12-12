package app.unscroll.data.remote

import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Anonymous sign-in. The session is saved by supabase-kt's session manager, so a relaunch reuses the same user. */
class AuthRepository(private val provider: SupabaseProvider) {
    private val mutex = Mutex()

    /**
     * Returns the signed-in user's id. Signs in anonymously only when no session was stored, and never twice at the
     * same time (that would create two auth users).
     */
    suspend fun ensureSignedIn(): Result<String> {
        val client = provider.client ?: return Result.failure(RemoteError(RemoteError.Kind.OFFLINE))
        return mutex.withLock {
            remoteCall {
                val auth = client.auth
                auth.awaitInitialization() // loads the stored session, if any
                auth.currentUserOrNull()?.id ?: run {
                    auth.signInAnonymously()
                    auth.currentUserOrNull()?.id ?: throw RemoteError(RemoteError.Kind.AUTH)
                }
            }
        }
    }

    /** The current user's id without any network call, or null when signed out or offline. */
    fun currentUserId(): String? = provider.client?.auth?.currentUserOrNull()?.id
}
