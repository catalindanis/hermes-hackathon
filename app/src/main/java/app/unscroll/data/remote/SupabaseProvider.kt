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
import io.ktor.client.engine.okhttp.OkHttp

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
    /**
     * Built on first use: usually by `AppContainer.startSession()` on the IO scope. Building is cheap and safe on the
     * main thread too (supabase-kt registers its lifecycle observer on Main itself).
     */
    val client: SupabaseClient? by lazy { build() }

    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()

    /** True when a URL and key were set but the client could not be built (for example, a malformed URL). */
    var buildFailed: Boolean = false
        private set

    private fun build(): SupabaseClient? {
        if (!isConfigured) return null
        return try {
            createSupabaseClient(url, anonKey) {
                this@SupabaseProvider.httpEngine?.let { httpEngine = it } ?: run { httpEngine = defaultHttpEngine() }
                install(Auth) {
                    // By default the session is dropped from memory while the app is in the background, which is
                    // exactly when the service shows friend notifications and the daily results are sent.
                    enableLifecycleCallbacks = false
                    configureAuth()
                }
                install(Postgrest)
                install(Realtime)
                configureClient()
            }
        } catch (e: Exception) {
            // A malformed URL fails here. Stay offline rather than crash on launch.
            buildFailed = true
            null
        }
    }
}

/** OkHttp, because Realtime needs WebSockets and Ktor's `Android` engine has none. */
internal fun defaultHttpEngine(): HttpClientEngine = OkHttp.create()
