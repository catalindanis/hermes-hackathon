package app.unscroll.data.remote

import app.unscroll.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.SupabaseClientBuilder
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.AuthConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.android.Android

/**
 * Builds the one Supabase client from `BuildConfig`. When the URL or key is empty (no `local.properties`) or the
 * client can't be built, [client] is null and the app runs in offline mode: repositories return
 * [RemoteError.Kind.OFFLINE] instead of crashing.
 */
class SupabaseProvider(
    private val url: String = BuildConfig.SUPABASE_URL,
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY,
    private val httpEngine: HttpClientEngine? = null,
    private val configureAuth: AuthConfig.() -> Unit = {},
    private val configureClient: SupabaseClientBuilder.() -> Unit = {}
) {
    /** Built on first use, off the main thread in practice (the session starts on the app's IO scope). */
    val client: SupabaseClient? by lazy { build() }

    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()

    private fun build(): SupabaseClient? {
        if (!isConfigured) return null
        return try {
            createSupabaseClient(url, anonKey) {
                this@SupabaseProvider.httpEngine?.let { httpEngine = it } ?: run { httpEngine = Android.create() }
                install(Auth) { configureAuth() }
                install(Postgrest)
                install(Realtime)
                configureClient()
            }
        } catch (e: Exception) {
            // A malformed URL fails here. Stay offline rather than crash on launch.
            null
        }
    }
}
