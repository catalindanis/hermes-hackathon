package app.unscroll.data.remote

import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The caller's row in `profiles`. RLS lets a user insert and update only their own row. */
class ProfileRepository(private val provider: SupabaseProvider, private val auth: AuthRepository) {
    /** Creates the caller's profile row if it doesn't exist yet. Leaves an existing name alone. */
    suspend fun ensureProfile(): Result<Unit> = withUser { userId ->
        table().upsert(ProfileId(userId)) { ignoreDuplicates = true }
        Unit
    }

    /** Trims [name] and saves it as the caller's display name (1 to [MAX_NAME_LENGTH] characters). */
    suspend fun setDisplayName(name: String): Result<Unit> {
        val trimmed = name.trim()
        // Postgres char_length counts code points, so an emoji counts as one character here too.
        val length = trimmed.codePointCount(0, trimmed.length)
        if (length == 0 || length > MAX_NAME_LENGTH) {
            return Result.failure(RemoteError(RemoteError.Kind.INVALID_INPUT, messageArgs = listOf(MAX_NAME_LENGTH)))
        }
        return withUser { userId ->
            table().upsert(ProfileRow(userId, trimmed))
            Unit
        }
    }

    /** The caller's display name, or null when it hasn't been set. */
    suspend fun displayName(): Result<String?> = withUser { userId ->
        table()
            .select { filter { eq("id", userId) } }
            .decodeSingleOrNull<ProfileRow>()
            ?.displayName
    }

    private fun table() = requireNotNull(provider.client).postgrest.from(TABLE)

    private suspend fun <T> withUser(block: suspend (userId: String) -> T): Result<T> = auth.ensureSignedIn().fold(
        onSuccess = { userId -> remoteCall { block(userId) } },
        onFailure = { Result.failure(it) }
    )

    @Serializable
    private data class ProfileId(val id: String)

    @Serializable
    private data class ProfileRow(val id: String, @SerialName("display_name") val displayName: String?)

    companion object {
        /** Matches the `char_length(display_name) <= 40` check in `profiles`. */
        const val MAX_NAME_LENGTH = 40
        private const val TABLE = "profiles"
    }
}
