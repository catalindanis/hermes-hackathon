package app.unscroll.ui.nav

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.util.Consumer
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.navigation.navOptions
import app.unscroll.ui.groups.GroupDetailScreen
import app.unscroll.ui.groups.GroupsScreen
import app.unscroll.ui.groups.GroupsViewModel
import app.unscroll.ui.groups.JoinGroupScreen
import app.unscroll.ui.onboarding.OnboardingScreen
import app.unscroll.ui.quests.QuestsScreen
import app.unscroll.ui.quests.QuestsViewModel
import app.unscroll.ui.reflection.ReflectionScreen
import app.unscroll.ui.settings.SettingsScreen
import app.unscroll.ui.settings.SettingsViewModel
import app.unscroll.ui.today.TodayScreen
import app.unscroll.ui.today.TodayViewModel

@Composable
fun UnscrollNavHost(navController: NavHostController = rememberNavController()) {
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
                val viewModel: TodayViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                TodayScreen(uiState)
            }
            composable(Routes.QUESTS) {
                val viewModel: QuestsViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                QuestsScreen(uiState)
            }
            composable(Routes.GROUPS) {
                val viewModel: GroupsViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                GroupsScreen(uiState)
            }
            composable(Routes.SETTINGS) {
                val viewModel: SettingsViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                SettingsScreen(uiState)
            }
            composable(Routes.ONBOARDING) { OnboardingScreen() }
            composable(Routes.REFLECTION) { ReflectionScreen() }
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
    }

    NewIntentDeepLinks(navController)
}

private fun NavHostController.openTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** NavHost handles the link that launched the activity; this handles links that arrive while it runs. */
@Composable
private fun NewIntentDeepLinks(navController: NavHostController) {
    val activity = LocalContext.current as? ComponentActivity ?: return
    DisposableEffect(activity, navController) {
        val listener =
            Consumer<Intent> { intent ->
                val link = intent.data
                if (link != null && navController.graph.hasDeepLink(link)) {
                    navController.navigate(link, navOptions { launchSingleTop = true })
                }
            }
        activity.addOnNewIntentListener(listener)
        onDispose { activity.removeOnNewIntentListener(listener) }
    }
}
