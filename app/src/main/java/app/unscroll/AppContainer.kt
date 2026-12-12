package app.unscroll

import android.content.Context
import android.util.Log
import app.unscroll.data.remote.AuthRepository
import app.unscroll.data.remote.ProfileRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.SupabaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency injection: app-wide singletons are created here. */
class AppContainer(val context: Context) {
    /** Work that outlives a screen (sign-in, sync). Failures in one job don't cancel the others. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val supabase = SupabaseProvider()
    val authRepository = AuthRepository(supabase)
    val profileRepository = ProfileRepository(supabase, authRepository)

    /** Signs in anonymously (once per install) and creates the profile row. Safe to call on every launch. */
    fun startSession() {
        if (!supabase.isConfigured) {
            Log.i(TAG, "Supabase is not configured: running offline")
            return
        }
        appScope.launch {
            profileRepository.ensureProfile().onFailure { error ->
                // Only the error kind, never the throwable: its cause can hold URLs with the user id.
                if (supabase.buildFailed) {
                    Log.w(TAG, "Supabase client could not be built: check SUPABASE_URL")
                } else {
                    Log.w(TAG, "Session start failed: ${(error as? RemoteError)?.kind}")
                }
            }
        }
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}
