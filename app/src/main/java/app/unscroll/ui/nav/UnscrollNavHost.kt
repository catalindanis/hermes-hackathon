package app.unscroll.ui.nav

import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.navigation.navOptions
import app.unscroll.AppContainer
import app.unscroll.BuildConfig
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Group
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.feed.FeedViewModel
import app.unscroll.ui.feed.feedViewModelFactory
import app.unscroll.ui.groups.EntryMode
import app.unscroll.ui.groups.ErrorMessage
import app.unscroll.ui.groups.GroupDetailViewModel
import app.unscroll.ui.groups.GroupEntryViewModel
import app.unscroll.ui.groups.GroupGoalScreen
import app.unscroll.ui.groups.GroupHomeActions
import app.unscroll.ui.groups.GroupHomeScreen
import app.unscroll.ui.groups.GroupStartActions
import app.unscroll.ui.groups.GroupStartScreen
import app.unscroll.ui.groups.GroupsViewModel
import app.unscroll.ui.groups.groupDetailViewModelFactory
import app.unscroll.ui.groups.groupEntryViewModelFactory
import app.unscroll.ui.groups.groupsViewModelFactory
import app.unscroll.ui.invite.InviteRoute
import app.unscroll.ui.plus.PlusRoute
import app.unscroll.ui.plus.PlusViewModel
import app.unscroll.ui.quests.QuestsScreen
import app.unscroll.ui.quests.QuestsViewModel
import app.unscroll.ui.quests.questsViewModelFactory
import app.unscroll.ui.reflection.ReflectionScreen
import app.unscroll.ui.reflection.ReflectionViewModel
import app.unscroll.ui.reflection.reflectionViewModelFactory
import app.unscroll.ui.settings.SettingsScreen
import app.unscroll.ui.settings.SettingsViewModel
import app.unscroll.ui.theme.UnscrollColors
import app.unscroll.ui.today.TodayScreen
import app.unscroll.ui.today.TodayViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun UnscrollNavHost(
    container: AppContainer,
    newLink: Uri?,
    onNewLinkHandled: () -> Unit,
    navController: NavHostController = rememberNavController()
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // The quest-done celebration is a full-screen moment, so the tab bar steps aside while it shows.
    var questCelebrating by remember { mutableStateOf(false) }
    val onTab = TopLevelDestination.entries.any { it.route == currentRoute }
    val showBar = onTab && !(currentRoute == Routes.QUESTS && questCelebrating)
    Scaffold(
        containerColor = UnscrollColors.Cream,
        bottomBar = { if (showBar) BottomBar(currentRoute, onSelect = navController::openTab) }
    ) { padding ->
        // A tab scrolls under the floating bar (each tab leaves room at its end); other screens stop above the
        // system navigation bar.
        val content = Modifier.padding(
            top = padding.calculateTopPadding(),
            bottom = if (showBar) 0.dp else padding.calculateBottomPadding()
        )
        NavHost(navController, startDestination = Routes.TODAY, modifier = content) {
            composable(Routes.TODAY) {
                val viewModel: TodayViewModel = viewModel(factory = TodayViewModel.Factory)
                val uiState by viewModel.uiState.collectAsState()
                LifecycleResumeEffect(viewModel) {
                    viewModel.refresh()
                    onPauseOrDispose {}
                }
                TodayScreen(
                    uiState,
                    onOpenReflection = { navController.openTab(TopLevelDestination.REFLECT) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS, navOptions { launchSingleTop = true }) },
                    onOpenInvite = { navController.navigate(Routes.INVITE, navOptions { launchSingleTop = true }) },
                    onOpenPlus = { navController.navigate(Routes.PLUS, navOptions { launchSingleTop = true }) },
                    onMandarinShown = viewModel::onMandarinShown
                )
            }
            composable(Routes.QUESTS) {
                val viewModel: QuestsViewModel = viewModel(factory = questsViewModelFactory(container))
                val uiState by viewModel.uiState.collectAsState()
                LifecycleResumeEffect(viewModel) {
                    viewModel.refresh()
                    onPauseOrDispose {}
                }
                val celebrating = uiState.celebration != null
                DisposableEffect(celebrating) {
                    questCelebrating = celebrating
                    onDispose { questCelebrating = false }
                }
                QuestsScreen(
                    uiState,
                    onDone = viewModel::markDone,
                    onDismissCelebration = viewModel::dismissCelebration
                )
            }
            composable(Routes.GROUPS) {
                GroupsTab(container, navController)
            }
            composable(Routes.GROUP_START) {
                GroupStartRoute(
                    container,
                    code = "",
                    onEntered = navController::replaceWithGroup,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.GROUP_GOAL) { entry ->
                val groupId = entry.arguments?.getString(Routes.ARG_ID).orEmpty()
                val viewModel: GroupDetailViewModel =
                    viewModel(key = groupId, factory = groupDetailViewModelFactory(container, groupId))
                val uiState by viewModel.uiState.collectAsState()
                LifecycleResumeEffect(viewModel) {
                    viewModel.refresh()
                    onPauseOrDispose {}
                }
                GroupGoalScreen(
                    uiState,
                    onStart = viewModel::startGoal,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.SETTINGS) {
                val viewModel: SettingsViewModel = viewModel(factory = settingsViewModelFactory(container))
                val uiState by viewModel.uiState.collectAsState()
                SettingsScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onTargetChange = viewModel::setTargetSelected,
                    onTimingChange = viewModel::changeTiming,
                    versionName = BuildConfig.VERSION_NAME,
                    onVersionTap = viewModel::onVersionTap,
                    onEnableDemo = viewModel::onEnableDemo,
                    onJumpToWeek = viewModel::onJumpToWeek,
                    onDisableDemo = viewModel::onDisableDemo,
                    onEvaluateToday = viewModel::onEvaluateToday,
                    onSetUpDemoGroup = viewModel::onSetUpDemoGroup
                )
            }
            composable(Routes.REFLECTION) {
                val viewModel: ReflectionViewModel = viewModel(factory = reflectionViewModelFactory(container))
                val uiState by viewModel.uiState.collectAsState()
                LifecycleResumeEffect(viewModel) {
                    viewModel.refresh()
                    onPauseOrDispose {}
                }
                ReflectionScreen(uiState, onTry = viewModel::tryExperiment)
            }
            composable(
                route = Routes.GROUP,
                deepLinks = listOf(navDeepLink { uriPattern = Routes.GROUP_DEEP_LINK })
            ) { entry ->
                val groupId = entry.arguments?.getString(Routes.ARG_ID).orEmpty()
                GroupHomeRoute(
                    container,
                    navController,
                    groupId,
                    groups = emptyList(),
                    onSwitchGroup = {},
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.JOIN,
                deepLinks = listOf(navDeepLink { uriPattern = Routes.JOIN_DEEP_LINK })
            ) { entry ->
                val code = entry.arguments?.getString(Routes.ARG_CODE).orEmpty()
                GroupStartRoute(
                    container,
                    code,
                    onEntered = navController::replaceWithGroup,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.PLUS) {
                PlusRoute(
                    container,
                    onBack = { navController.popBackStack() },
                    onOpenInvite = { navController.navigate(Routes.INVITE, navOptions { launchSingleTop = true }) }
                )
            }
            composable(Routes.INVITE) {
                InviteRoute(container, onBack = { navController.popBackStack() })
            }
            composable(
                route = Routes.INVITE_CODE,
                deepLinks = listOf(navDeepLink { uriPattern = Routes.INVITE_DEEP_LINK })
            ) {
                // The app is past onboarding here, the only place a code can be used (ADR 0007).
                InviteRoute(container, onBack = { navController.popBackStack() }, openedFromLink = true)
            }
        }

        // NavHost handles the link that launched the activity; this handles links that arrive later.
        // It stays after NavHost, which is what sets the graph.
        LaunchedEffect(newLink) {
            if (newLink != null) {
                if (navController.graph.hasDeepLink(newLink)) {
                    navController.navigate(newLink, navOptions { launchSingleTop = true })
                }
                onNewLinkHandled()
            }
        }
    }
}

/** The Group tab: the start screen until the person is in a group, then that group's home. */
@Composable
private fun GroupsTab(container: AppContainer, navController: NavHostController) {
    val viewModel: GroupsViewModel = viewModel(factory = groupsViewModelFactory(container))
    val uiState by viewModel.uiState.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = uiState.groups.sortedByDescending { it.createdAt }
    val selected = groups.firstOrNull { it.id == selectedId } ?: groups.firstOrNull()
    when {
        uiState.isLoading && groups.isEmpty() -> LoadingScreen()
        selected != null -> GroupHomeRoute(
            container,
            navController,
            selected.id,
            groups,
            onSwitchGroup = { selectedId = it }
        )
        uiState.error != null && uiState.error?.kind != RemoteError.Kind.OFFLINE -> Column(Modifier.padding(20.dp)) {
            uiState.error?.let { ErrorMessage(it, onRetry = viewModel::refresh) }
        }
        else -> GroupStartRoute(
            container,
            code = "",
            onEntered = {
                selectedId = it
                viewModel.refresh()
            }
        )
    }
}

@Composable
private fun GroupHomeRoute(
    container: AppContainer,
    navController: NavHostController,
    groupId: String,
    groups: List<Group>,
    onSwitchGroup: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val detailViewModel: GroupDetailViewModel =
        viewModel(key = groupId, factory = groupDetailViewModelFactory(container, groupId))
    val feedViewModel: FeedViewModel =
        viewModel(key = "feed_$groupId", factory = feedViewModelFactory(container, groupId))
    val detail by detailViewModel.uiState.collectAsState()
    val feed by feedViewModel.uiState.collectAsState()
    LifecycleResumeEffect(detailViewModel) {
        detailViewModel.refresh()
        // Live updates can miss events while the screen was away.
        feedViewModel.refresh()
        onPauseOrDispose {}
    }
    GroupHomeScreen(
        detail = detail,
        feed = feed,
        groups = groups,
        maxMembers = container.config.group.maxMembers,
        actions = GroupHomeActions(
            onRetry = {
                detailViewModel.refresh()
                feedViewModel.refresh()
            },
            onAddGoal = { navController.navigate(Routes.groupGoal(groupId), navOptions { launchSingleTop = true }) },
            onAddGroup = { navController.navigate(Routes.GROUP_START, navOptions { launchSingleTop = true }) },
            onSwitchGroup = onSwitchGroup,
            onToggleReaction = feedViewModel::toggleReaction,
            onEncourage = feedViewModel::encourage,
            onHideName = feedViewModel::setHideNameToday
        ),
        onBack = onBack
    )
}

@Composable
private fun GroupStartRoute(
    container: AppContainer,
    code: String,
    onEntered: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    // Keyed by the code: a second invite link reuses this destination and needs its own form.
    val viewModel: GroupEntryViewModel =
        viewModel(key = "start_$code", factory = groupEntryViewModelFactory(container, EntryMode.JOIN, code))
    val uiState by viewModel.uiState.collectAsState()
    GroupStartScreen(
        uiState,
        maxMembers = container.config.group.maxMembers,
        actions = GroupStartActions(
            onPersonNameChange = viewModel::onPersonNameChange,
            onPersonEmojiChange = viewModel::onPersonEmojiChange,
            onCodeChange = viewModel::onCodeChange,
            onGroupNameChange = viewModel::onGroupNameChange,
            onGroupEmojiChange = viewModel::onGroupEmojiChange,
            onJoin = viewModel::join,
            onCreate = viewModel::create,
            onRetry = viewModel::loadProfile,
            onEntered = onEntered
        ),
        onBack = onBack
    )
}

/** Back from the new group goes to where the form was opened from, not to the form. */
private fun NavHostController.replaceWithGroup(groupId: String) {
    popBackStack()
    // Single top: a link to the group already on screen must not stack it twice.
    navigate(Routes.group(groupId), navOptions { launchSingleTop = true })
}

// The Plus end date is real time, so it is shown in the wall clock's zone.
internal fun plusViewModelFactory(container: AppContainer) = viewModelFactory {
    initializer {
        PlusViewModel(
            repository = container.plusRepository,
            access = container.accessGate.state,
            plusUntil = container.settingsStore.settings.map { it.plusUntil }.distinctUntilChanged(),
            config = container.config.plus,
            zone = container.wallClock.zone
        )
    }
}

// The work runs in the app scope, so leaving the screen doesn't stop a half-written seed.
internal fun settingsViewModelFactory(container: AppContainer) = viewModelFactory {
    initializer {
        SettingsViewModel(
            settings = container.settingsStore,
            baseConfig = container.baseConfig,
            enableDemo = { container.appScope.async { container.demoController.enable() }.await() },
            disableDemo = { container.appScope.async { container.demoController.disable() }.await() },
            jumpToDemoWeek = { week ->
                container.appScope.async { container.demoController.jumpToWeek(week) }.await()
            },
            evaluateToday = { container.appScope.async { container.goalEvaluator.run(includeToday = true) }.await() },
            setUpDemoGroup = { container.appScope.async { container.demoGroupSeeder.seed() }.await() },
            // Only the error type: a message could hold package names.
            logFailure = { Log.w("Settings", "Demo mode failed: ${it.javaClass.simpleName}") }
        )
    }
}

private fun NavHostController.openTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
