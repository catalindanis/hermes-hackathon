package app.unscroll.data.remote

import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The `app_config` table: remote values for config keys, read-only for signed-in users. */
class AppConfigRepository(private val provider: SupabaseProvider, private val auth: AuthRepository) {
    /** All rows, in the flat-key format of `ConfigOverrides.merge`. Signs in first if needed. */
    suspend fun fetch(): Result<Map<String, JsonElement>> = auth.ensureSignedIn().fold(
        onSuccess = {
            remoteCall {
                requireNotNull(provider.client).postgrest.from(TABLE)
                    .select()
                    .decodeList<Row>()
                    .associate { it.key to it.value }
            }
        },
        onFailure = { Result.failure(it) }
    )

    @Serializable
    private data class Row(val key: String, val value: JsonElement)

    private companion object {
        const val TABLE = "app_config"
    }
}
