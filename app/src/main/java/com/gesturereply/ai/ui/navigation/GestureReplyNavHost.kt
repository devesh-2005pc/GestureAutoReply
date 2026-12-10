package com.gesturereply.ai.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gesturereply.ai.data.GestureCoordinator
import com.gesturereply.ai.ui.activity.ActivityScreen
import com.gesturereply.ai.ui.components.GestureReplyBackdrop
import com.gesturereply.ai.ui.gesture.GestureControlScreen
import com.gesturereply.ai.ui.gesture.GestureControlViewModel
import com.gesturereply.ai.ui.home.HomeScreen
import com.gesturereply.ai.ui.home.HomeViewModel
import com.gesturereply.ai.ui.laptop.LaptopConnectionScreen
import com.gesturereply.ai.ui.laptop.LaptopConnectionViewModel
import com.gesturereply.ai.ui.onboarding.PermissionOnboardingScreen
import com.gesturereply.ai.ui.settings.SettingsScreen
import com.gesturereply.ai.ui.settings.SettingsViewModel
import com.gesturereply.ai.ui.theme.CyanAccent
import com.gesturereply.ai.ui.theme.MidnightSurface
import com.gesturereply.ai.ui.theme.TextSecondary
import kotlinx.coroutines.launch

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home),
    GESTURE("gesture", "Gesture", Icons.Rounded.Face),
    LAPTOP("laptop", "Laptop", Icons.Rounded.Computer),
    ACTIVITY("activity", "Activity", Icons.Rounded.History),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

@Composable
fun GestureReplyNavHost(
    coordinator: GestureCoordinator
) {
    val scope = rememberCoroutineScope()
    val onboardingDone by coordinator.onboardingCompleted.collectAsStateWithLifecycle()

    if (onboardingDone == null) {
        GestureReplyBackdrop {}
        return
    }

    if (onboardingDone == false) {
        GestureReplyBackdrop {
            PermissionOnboardingScreen(
                onContinue = {
                    scope.launch {
                        coordinator.settingsDataStore.setOnboardingCompleted(true)
                    }
                }
            )
        }
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.HOME.route

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(coordinator)
    )
    val gestureViewModel: GestureControlViewModel = viewModel(
        factory = GestureControlViewModel.Factory(coordinator)
    )
    val laptopViewModel: LaptopConnectionViewModel = viewModel(
        factory = LaptopConnectionViewModel.Factory(coordinator)
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(coordinator)
    )

    val activities by coordinator.repository.recentActivities.collectAsStateWithLifecycle()

    val navigateTo: (AppDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    GestureReplyBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(
                    containerColor = MidnightSurface.copy(alpha = 0.92f)
                ) {
                    AppDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(dest) },
                            icon = {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CyanAccent,
                                selectedTextColor = CyanAccent,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = CyanAccent.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = AppDestination.HOME.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(AppDestination.HOME.route) {
                    HomeScreen(
                        viewModel = homeViewModel,
                        onOpenGestureControl = { navigateTo(AppDestination.GESTURE) },
                        onOpenLaptopConnection = { navigateTo(AppDestination.LAPTOP) },
                        onOpenActivity = { navigateTo(AppDestination.ACTIVITY) }
                    )
                }
                composable(AppDestination.GESTURE.route) {
                    GestureControlScreen(viewModel = gestureViewModel)
                }
                composable(AppDestination.LAPTOP.route) {
                    LaptopConnectionScreen(viewModel = laptopViewModel)
                }
                composable(AppDestination.ACTIVITY.route) {
                    ActivityScreen(
                        activities = activities,
                        onClearHistory = { coordinator.repository.clearActivityHistory() }
                    )
                }
                composable(AppDestination.SETTINGS.route) {
                    SettingsScreen(viewModel = settingsViewModel)
                }
            }
        }
    }
}
