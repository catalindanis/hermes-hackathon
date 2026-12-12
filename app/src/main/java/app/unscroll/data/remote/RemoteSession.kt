package app.unscroll.data.remote

import io.github.jan.supabase.SupabaseClient

/**
 * The step every remote repository starts with: make sure the user is signed in, then run [block] against the
 * client and turn any failure into a [RemoteError]. Without a configured client the result is
 * [RemoteError.Kind.OFFLINE] (from [AuthRepository.ensureSignedIn]), so a repository never crashes an offline build.
 */
internal class RemoteSession(private val provider: SupabaseProvider, private val auth: AuthRepository) {
    suspend fun <T> run(block: suspend (client: SupabaseClient, userId: String) -> T): Result<T> =
        auth.ensureSignedIn().fold(
            onSuccess = { userId ->
                remoteCall { block(requireNotNull(provider.client) { "signed in without a client" }, userId) }
            },
            onFailure = { Result.failure(it) }
        )
}
