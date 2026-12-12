package app.unscroll.ui.nav

import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import app.unscroll.ui.groups.GroupDetailScreen
import app.unscroll.ui.groups.GroupsScreen
import app.unscroll.ui.groups.GroupsViewModel
import app.unscroll.ui.groups.JoinGroupScreen
import app.unscroll.ui.quests.QuestsScreen
import app.unscroll.ui.quests.QuestsViewModel
import app.unscroll.ui.quests.questsViewModelFactory
import app.unscroll.ui.reflection.ReflectionScreen
import app.unscroll.ui.reflection.ReflectionViewModel
import app.unscroll.ui.reflection.reflectionViewModelFactory
import app.unscroll.ui.settings.SettingsScreen
import app.unscroll.ui.settings.SettingsViewModel
import app.unscroll.ui.today.TodayScreen
import app.unscroll.ui.today.TodayViewModel
import kotlinx.coroutines.async

@Composable
fun UnscrollNavHost(
    container: AppContainer,
    newLink: Uri?,
    onNewLinkHandled: () -> Unit,
    navController: NavHostController = rememberNavController()
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (TopLevelDestination.entries.any { it.route == currentRoute }) {
                BottomBar(currentRoute, onSelect = navController::openTab)
            }
        }
    ) { padding ->
        NavHost(navController, startDestination = Routes.TODAY, modifier = Modifier.padding(padding)) {
            composable(Routes.TODAY) {
                val viewModel: TodayViewModel = viewModel(factory = TodayViewModel.Factory)
                val uiState by viewModel.uiState.collectAsState()
                LifecycleResumeEffect(viewModel) {
                    viewModel.refresh()
                    onPauseOrDispose {}
                }
                TodayScreen(
                    uiState,
                    onOpenReflection = {
                        navController.navigate(Routes.REFLECTION, navOptions { launchSingleTop = true })
                    }
                )
            }
            composable(Routes.QUESTS) {
                val viewModel: QuestsViewModel = viewModel(factory = questsViewModelFactory(container))
                val uiState by viewModel.uiState.collectAsState()
                LifecycleResumeEffect(viewModel) {
                    viewModel.refresh()
                    onPauseOrDispose {}
                }
                QuestsScreen(uiState, onDone = viewModel::markDone)
            }
            composable(Routes.GROUPS) {
                val viewModel: GroupsViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                GroupsScreen(uiState)
            }
            composable(Routes.SETTINGS) {
                val viewModel: SettingsViewModel = viewModel(factory = settingsViewModelFactory(container))
                val uiState by viewModel.uiState.collectAsState()
                SettingsScreen(
                    uiState = uiState,
                    onTargetChange = viewModel::setTargetSelected,
                    onTimingChange = viewModel::changeTiming,
                    versionName = BuildConfig.VERSION_NAME,
                    onVersionTap = viewModel::onVersionTap,
                    onEnableDemo = viewModel::onEnableDemo,
                    onDisableDemo = viewModel::onDisableDemo,
                    onEvaluateToday = viewModel::onEvaluateToday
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
            composable(Routes.GROUP) { entry ->
                GroupDetailScreen(groupId = entry.arguments?.getString(Routes.ARG_ID).orEmpty())
            }
            composable(
                route = Routes.JOIN,
                deepLinks = listOf(navDeepLink { uriPattern = Routes.JOIN_DEEP_LINK })
            ) { entry ->
                JoinGroupScreen(inviteCode = entry.arguments?.getString(Routes.ARG_CODE).orEmpty())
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

// The work runs in the app scope, so leaving the screen doesn't stop a half-written seed.
private fun settingsViewModelFactory(container: AppContainer) = viewModelFactory {
    initializer {
        SettingsViewModel(
            settings = container.settingsStore,
            baseConfig = container.baseConfig,
            enableDemo = { container.appScope.async { container.demoController.enable() }.await() },
            disableDemo = { container.appScope.async { container.demoController.disable() }.await() },
            evaluateToday = { container.appScope.async { container.goalEvaluator.run(includeToday = true) }.await() },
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
