package app.unscroll

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.data.remote.AuthRepository
import app.unscroll.data.remote.ProfileRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.SupabaseProvider
import app.unscroll.demo.DemoController
import app.unscroll.demo.DemoSeeder
import app.unscroll.engine.catalog.CatalogParser
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.catalog.QuestCatalog
import app.unscroll.engine.catalog.SuggestionCatalog
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.time.Clock
import app.unscroll.engine.time.DemoClock
import app.unscroll.engine.time.SystemClock
import app.unscroll.overlay.CardController
import app.unscroll.overlay.cards.RoomCardRecorder
import app.unscroll.overlay.cards.SuggestionPicker
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency injection: app-wide singletons are created here. */
class AppContainer(val context: Context) {
    /** Work that outlives a screen (sign-in, sync). Failures in one job don't cancel the others. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Matches assets/config/defaults.json until the loaded config is wired (#30).
    private val demoClock = DemoClock(SystemClock(), AppConfig().demo.timeScale)

    /** The only time source. It is the real time until demo mode speeds it up. */
    val clock: Clock = demoClock

    val database: UnscrollDatabase by lazy { UnscrollDatabase.create(context) }

    val localRepository: LocalRepository by lazy { LocalRepository(database, clock) }

    val settingsStore: SettingsStore by lazy {
        // Kotlin defaults match assets/config/defaults.json until the loaded config is wired (#30).
        SettingsStore(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
            ) { context.preferencesDataStoreFile("settings") },
            defaultTargets = AppConfig().targets.defaultPackages.toSet()
        )
    }

    val questCatalog: QuestCatalog by lazy { CatalogParser.quests(readCatalog("quests")) }
    val suggestionCatalog: SuggestionCatalog by lazy { CatalogParser.suggestions(readCatalog("suggestions")) }
    val promptCatalog: PromptCatalog by lazy { CatalogParser.prompts(readCatalog("prompts")) }

    private fun readCatalog(name: String): String =
        context.assets.open("catalog/$name.json").bufferedReader().use { it.readText() }

    /** The only randomness source; tests build their own with a fixed seed. */
    val random: Random = Random.Default

    // Kotlin defaults match assets/config/defaults.json until the loaded config is wired (#30).
    val config: AppConfig = AppConfig()

    /** Card interventions in overlay windows. Main thread only. #16 sets `onOutcome` and plugs in the bandit. */
    val cardController: CardController by lazy {
        CardController(
            context = context,
            prompts = promptCatalog,
            suggestions = SuggestionPicker(suggestionCatalog, random),
            config = config,
            recorder = RoomCardRecorder(localRepository),
            clock = clock,
            variantPicker = { _, variants -> variants.random(random) }
        )
    }

    val demoController: DemoController by lazy {
        DemoController(demoClock, settingsStore, localRepository, DemoSeeder(localRepository, clock))
    }

    val supabase = SupabaseProvider()
    val authRepository = AuthRepository(supabase)
    val profileRepository = ProfileRepository(supabase, authRepository)

    /** Continues demo time if demo mode was on when the process ended. */
    fun restoreDemo() {
        appScope.launch { demoController.restore() }
    }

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
