package app.unscroll

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.unscroll.access.AccessGate
import app.unscroll.config.ConfigLoader
import app.unscroll.config.RemoteConfigCache
import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.LocalUsageHistory
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.data.remote.AppConfigRepository
import app.unscroll.data.remote.AuthRepository
import app.unscroll.data.remote.FeedRepository
import app.unscroll.data.remote.FriendsRepository
import app.unscroll.data.remote.GoalRepository
import app.unscroll.data.remote.GroupRepository
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.ProfileRepository
import app.unscroll.data.remote.RealtimeFriendChangeSource
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.SupabasePlusRepository
import app.unscroll.data.remote.SupabaseProvider
import app.unscroll.demo.DemoController
import app.unscroll.demo.DemoGroupSeeder
import app.unscroll.demo.DemoSeeder
import app.unscroll.engine.bandit.VariantSelector
import app.unscroll.engine.catalog.CatalogParser
import app.unscroll.engine.catalog.CategoryCatalog
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.catalog.QuestCatalog
import app.unscroll.engine.catalog.SuggestionCatalog
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.goals.GoalMetricRegistry
import app.unscroll.engine.insights.InsightCatalog
import app.unscroll.engine.insights.InsightCatalogParser
import app.unscroll.engine.interventions.InterventionPolicy
import app.unscroll.engine.progress.ForgivingProgress
import app.unscroll.engine.time.Clock
import app.unscroll.engine.time.DemoClock
import app.unscroll.engine.time.SystemClock
import app.unscroll.notifications.AndroidFriendsNotifier
import app.unscroll.notifications.FriendsListener
import app.unscroll.overlay.AndroidInterventionSurface
import app.unscroll.overlay.BanditStore
import app.unscroll.overlay.CardController
import app.unscroll.overlay.InterventionCoordinator
import app.unscroll.overlay.OverlayManager
import app.unscroll.overlay.cards.RoomCardRecorder
import app.unscroll.overlay.cards.SuggestionPicker
import app.unscroll.sensing.AndroidUsageEventSource
import app.unscroll.sensing.UsageEventSource
import app.unscroll.sensing.UsageHistoryImporter
import app.unscroll.sensing.UsageMonitor
import app.unscroll.sync.GoalEvaluator
import app.unscroll.sync.GoalSyncScheduler
import app.unscroll.sync.LocalGoalUsageSource
import app.unscroll.sync.ReferralReporter
import app.unscroll.sync.RepositoryGoalSyncRemote
import app.unscroll.ui.groups.RemoteGroupsData
import java.io.File
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Manual dependency injection: app-wide singletons are created here. */
class AppContainer(val context: Context) {
    /** Work that outlives a screen (sign-in, sync). Failures in one job don't cancel the others. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val configLoader = ConfigLoader(
        readDefaults = { context.assets.open(CONFIG_ASSET).bufferedReader().use { it.readText() } },
        cache = RemoteConfigCache(File(context.filesDir, CONFIG_CACHE)),
        // The type only: a message could hold a URL with the user id.
        logFailure = { message, e -> Log.w(TAG, "$message: ${e::class.java.simpleName}") }
    )

    /** Defaults and the cached remote `app_config`, without the person's own values. */
    val baseConfig: AppConfig by lazy { configLoader.base() }

    private val demoClock = DemoClock(SystemClock(), baseConfig.demo.timeScale)

    /** The only time source. It is the real time until demo mode speeds it up. */
    val clock: Clock = demoClock

    /**
     * The phone's real clock, for what demo mode can't speed up: reading `UsageStatsManager` (its event times are
     * wall-clock) and the dates of group goals, which come from the server. Everything else uses [clock].
     */
    val wallClock: Clock = SystemClock()

    /**
     * [baseConfig] with the person's own values on top, fixed for this process: a new fetch or a changed setting
     * applies on the next launch. The first read waits for the small settings file.
     */
    val config: AppConfig by lazy {
        val overrides = runBlocking { settingsStore.settings.first() }.configOverrides
        configLoader.withUserOverrides(baseConfig, overrides)
    }

    val database: UnscrollDatabase by lazy { UnscrollDatabase.create(context) }

    val localRepository: LocalRepository by lazy { LocalRepository(database, clock) }

    val settingsStore: SettingsStore by lazy {
        SettingsStore(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
            ) { context.preferencesDataStoreFile("settings") },
            defaultTargets = baseConfig.targets.defaultPackages.toSet()
        )
    }

    /** May the app work: free days, bonus days or Plus (ADR 0007). */
    val accessGate: AccessGate by lazy { AccessGate(settingsStore, clock, wallClock, config.access) }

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

    private val cardRecorder by lazy { RoomCardRecorder(localRepository) }

    /** Intervention writes (shows, bandit arms). A failed write is logged, never thrown. */
    private val interventionScope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.IO +
                CoroutineExceptionHandler { _, e ->
                    Log.w(TAG, "Intervention write failed: ${e::class.java.simpleName}")
                }
        )

    /** Card interventions in overlay windows. Main thread only. [interventionCoordinator] sets its callbacks. */
    val cardController: CardController by lazy {
        CardController(
            context = context,
            prompts = promptCatalog,
            suggestions = SuggestionPicker(suggestionCatalog, random),
            config = config,
            recorder = cardRecorder,
            clock = clock
        )
    }

    /** The on-device bandit and its Room copy; `UsageMonitorService` restores it before the first pick. */
    val banditStore: BanditStore by lazy {
        BanditStore(localRepository, VariantSelector(config.bandit, random), clock)
    }

    val interventionPolicy: InterventionPolicy by lazy {
        InterventionPolicy(config, banditStore.selector, promptCatalog)
    }

    /** Sensing events to policy decisions to overlay windows. Create and use it on the main thread. */
    val interventionCoordinator: InterventionCoordinator by lazy {
        InterventionCoordinator(
            interventionPolicy,
            AndroidInterventionSurface(overlay, cardController),
            cardRecorder,
            clock,
            interventionScope
        ).also { coordinator ->
            cardController.onDismissed = coordinator::onDismissed
            cardController.onOutcome = { outcome -> interventionScope.launch { banditStore.reward(outcome) } }
        }
    }

    val demoController: DemoController by lazy {
        val seeder = DemoSeeder(localRepository, clock, config.targets.defaultPackages)
        DemoController(demoClock, settingsStore, localRepository, seeder)
    }

    val supabase = SupabaseProvider()
    val authRepository = AuthRepository(supabase)
    val profileRepository = ProfileRepository(supabase, authRepository)
    private val appConfigRepository = AppConfigRepository(supabase, authRepository)
    val groupRepository = GroupRepository(supabase, authRepository)
    val goalRepository = GoalRepository(supabase, authRepository)
    val feedRepository = FeedRepository(supabase, authRepository)

    /** "Has Plus" (ADR 0006). Real time, not the demo clock: the server's end date is real time. */
    val plusRepository: PlusRepository = SupabasePlusRepository(supabase, authRepository, wallClock, settingsStore)

    /** Reports an invited person's ripe mandarin, also while the gate is locked (ADR 0007). */
    val referralReporter: ReferralReporter by lazy {
        ReferralReporter(
            plus = plusRepository,
            history = LocalUsageHistory(localRepository),
            settings = settingsStore.settings,
            clock = clock,
            config = config,
            awaitDemo = { demoController.restore() },
            log = { Log.w("Referral", it) }
        )
    }

    /** Sends the referral report in the app's scope, so leaving a screen doesn't cancel it. */
    fun reportReferral() {
        appScope.launch { referralReporter.report() }
    }

    /** The demo's server side: the "Night Owls" group and its goal. */
    val demoGroupSeeder: DemoGroupSeeder by lazy {
        DemoGroupSeeder(RemoteGroupsData(groupRepository, goalRepository, profileRepository), wallClock)
    }

    private val friendsRepository by lazy {
        FriendsRepository(
            supabase,
            authRepository,
            groupRepository,
            RealtimeFriendChangeSource(supabase, config.friends.joinTimeoutSeconds.seconds)
        )
    }

    /** Encouragements and reactions to local notifications. `UsageMonitorService` runs it while it is alive. */
    val friendsListener: FriendsListener by lazy {
        FriendsListener(
            // Null too when the URL is malformed: no point retrying that every few seconds.
            isConfigured = { supabase.client != null },
            notices = friendsRepository::notices,
            notifier = AndroidFriendsNotifier(context),
            reconnectDelay = config.friends.reconnectDelaySeconds.seconds,
            // The type only: a message could hold a URL with the user id.
            logFailure = { message, e -> Log.w(TAG, "$message: ${e::class.java.simpleName}") }
        )
    }

    val categoryCatalog: CategoryCatalog by lazy { CatalogParser.categories(readCatalog("categories")) }

    /** Decides each day's group goals on the device and sends only the answers (#21). */
    val goalEvaluator: GoalEvaluator by lazy {
        GoalEvaluator(
            remote = RepositoryGoalSyncRemote(goalRepository, groupRepository),
            usage = LocalGoalUsageSource(localRepository, clock),
            settings = settingsStore,
            metrics = GoalMetricRegistry.create(categoryCatalog, clock),
            progress = ForgivingProgress(config.progress, clock),
            clock = clock,
            log = { Log.w("GoalSync", it) }
        )
    }

    /** Continues demo time if demo mode was on when the process ended. */
    fun restoreDemo() {
        appScope.launch { demoController.restore() }
    }

    /** Plans the daily goal evaluation and one run now for missed days. Safe to call on every launch. */
    fun startGoalSync() {
        if (!supabase.isConfigured) return
        appScope.launch { GoalSyncScheduler.schedule(context, wallClock, config.goals) }
    }

    /**
     * Signs in anonymously (once per install), creates the profile row and caches the remote config for the next
     * launch. Safe to call on every launch.
     */
    fun startSession() {
        if (!supabase.isConfigured) {
            Log.i(TAG, "Supabase is not configured: running offline")
            return
        }
        appScope.launch { configLoader.refresh(appConfigRepository::fetch) }
        reportReferral()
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
        const val CONFIG_ASSET = "config/defaults.json"
        const val CONFIG_CACHE = "app_config.json"
    }
}
