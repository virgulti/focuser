package app.focuser.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.navArgument
import app.focuser.ui.history.HistoryScreen
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.focuser.R
import app.focuser.system.shouldShowOnboarding
import app.focuser.ui.dashboard.DashboardScreen
import app.focuser.ui.onboarding.OnboardingScreen
import app.focuser.ui.rememberAppContainer
import app.focuser.ui.settings.SettingsScreen
import app.focuser.ui.suggestions.SuggestionsScreen
import app.focuser.ui.tasks.TasksScreen
import kotlinx.coroutines.flow.first

/** Picks the start destination (onboarding if first run or a critical permission is missing), then shows the app. */
@Composable
fun FocuserNavHost() {
    val container = rememberAppContainer()
    val start by produceState<String?>(null) {
        val completed = container.settingsRepository.onboardingCompleted.first()
        val onboarding = shouldShowOnboarding(container.permissionChecker.check(), completed)
        value = if (onboarding) Routes.ONBOARDING else Routes.DASHBOARD
    }
    start?.let { AppScaffold(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScaffold(startRoute: String) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: startRoute
    val isDashboard = route == Routes.DASHBOARD

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titleForRoute(route))) },
                navigationIcon = {
                    if (!isDashboard && route != Routes.ONBOARDING) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    }
                },
                actions = {
                    if (isDashboard) {
                        OverflowMenu { dest ->
                            navController.navigate(dest.route) { launchSingleTop = true }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onContinue = {
                    navController.navigate(Routes.DASHBOARD) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                })
            }
            composable(Routes.DASHBOARD) {
                DashboardScreen(onOpenHistory = {
                    navController.navigate(Routes.history(onlyUnassigned = true)) { launchSingleTop = true }
                })
            }
            composable(
                Routes.HISTORY_PATTERN,
                arguments = listOf(
                    navArgument(Routes.ARG_ONLY_UNASSIGNED) {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                HistoryScreen(onlyUnassigned = entry.arguments?.getBoolean(Routes.ARG_ONLY_UNASSIGNED) ?: false)
            }
            composable(Routes.TASKS) { TasksScreen() }
            composable(Routes.SUGGESTIONS) { SuggestionsScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(onOpenOnboarding = {
                    navController.navigate(Routes.ONBOARDING) { launchSingleTop = true }
                })
            }
        }
    }
}

@Composable
private fun OverflowMenu(onSelect: (MenuDestination) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MenuDestination.entries.forEach { dest ->
                DropdownMenuItem(
                    text = { Text(stringResource(dest.titleRes)) },
                    onClick = {
                        expanded = false
                        onSelect(dest)
                    },
                )
            }
        }
    }
}

/** Temporary screen until the real ones arrive (TASK-14..21). */
@Composable
private fun PlaceholderScreen(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title)
    }
}
