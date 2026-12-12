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
import app.unscroll.data.remote.FeedRepository
import app.unscroll.data.remote.GoalRepository
import app.unscroll.data.remote.GroupRepository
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
import app.unscroll.engine.config.AppConfigParser
import app.unscroll.engine.insights.InsightCatalog
import app.unscroll.engine.insights.InsightCatalogParser
import app.unscroll.engine.time.Clock
import app.unscroll.engine.time.DemoClock
import app.unscroll.engine.time.SystemClock
import app.unscroll.overlay.CardController
import app.unscroll.overlay.OverlayManager
import app.unscroll.overlay.cards.RoomCardRecorder
import app.unscroll.overlay.cards.SuggestionPicker
import app.unscroll.sensing.AndroidUsageEventSource
import app.unscroll.sensing.UsageEventSource
import app.unscroll.sensing.UsageHistoryImporter
import app.unscroll.sensing.UsageMonitor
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

    /**
     * The phone's real clock, only for reading `UsageStatsManager` (its event times are wall-clock). Everything
     * that is recorded or decided uses [clock].
     */
    val wallClock: Clock = SystemClock()

    /** `assets/config/defaults.json`; the remote `app_config` overlay comes with #30. */
    val config: AppConfig by lazy { loadConfig() }

    val database: UnscrollDatabase by lazy { UnscrollDatabase.create(context) }

    val localRepository: LocalRepository by lazy { LocalRepository(database, clock) }

    val settingsStore: SettingsStore by lazy {
        SettingsStore(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
            ) { context.preferencesDataStoreFile("settings") },
            defaultTargets = config.targets.defaultPackages.toSet()
        )
    }

    val usageEventSource: UsageEventSource by lazy { AndroidUsageEventSource(context) }

    /** Sensing state shared by the service and its consumers (#16 collects [UsageMonitor.events]). */
    val usageMonitor: UsageMonitor by lazy {
        UsageMonitor(
            repo = localRepository,
            settingsStore = settingsStore,
            importer = UsageHistoryImporter(
                usageEventSource,
                localRepository,
                settingsStore,
                config.session,
                wallClock
            ),
            config = config,
            clock = clock
        )
    }

    val questCatalog: QuestCatalog by lazy { CatalogParser.quests(readCatalog("quests")) }
    val suggestionCatalog: SuggestionCatalog by lazy { CatalogParser.suggestions(readCatalog("suggestions")) }
    val promptCatalog: PromptCatalog by lazy { CatalogParser.prompts(readCatalog("prompts")) }

    val insightCatalog: InsightCatalog by lazy { InsightCatalogParser.parse(readCatalog("insights")) }

    private fun readCatalog(name: String): String =
        context.assets.open("catalog/$name.json").bufferedReader().use { it.readText() }

    /** The only overlay of the process for the ambient layers: create and use it on the main thread. */
    val overlay: OverlayManager by lazy { OverlayManager(context) }

    /** The only randomness source; tests build their own with a fixed seed. */
    val random: Random = Random.Default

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
    val groupRepository = GroupRepository(supabase, authRepository)
    val goalRepository = GoalRepository(supabase, authRepository)
    val feedRepository = FeedRepository(supabase, authRepository)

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

    private fun loadConfig(): AppConfig = try {
        context.assets.open(CONFIG_ASSET).bufferedReader().use { AppConfigParser.parse(it.readText()) }
    } catch (e: Exception) {
        // A missing or broken file keeps the Kotlin defaults, which match it.
        Log.w(TAG, "Could not read $CONFIG_ASSET: ${e::class.java.simpleName}")
        AppConfig()
    }

    private companion object {
        const val TAG = "AppContainer"
        const val CONFIG_ASSET = "config/defaults.json"
    }
}
