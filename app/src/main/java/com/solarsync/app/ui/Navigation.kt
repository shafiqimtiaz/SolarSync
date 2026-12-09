package com.solarsync.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.solarsync.app.ui.screens.*

object Routes {
    const val DASHBOARD = "dashboard"
    const val HEART_RATE = "heart_rate"
    const val STEPS = "steps"
    const val BATTERY = "battery"
    const val HISTORY = "history"
    const val DEBUG = "debug"
}

private data class TopLevelTab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TopLevelTab(Routes.DASHBOARD, "Today", Icons.Rounded.WbSunny),
    TopLevelTab(Routes.HEART_RATE, "Heart", Icons.Rounded.Favorite),
    TopLevelTab(Routes.STEPS, "Steps", Icons.AutoMirrored.Rounded.DirectionsWalk),
    TopLevelTab(Routes.HISTORY, "History", Icons.Rounded.History)
)

@Composable
fun SolarBottomBar(
    selectedRoute: String?,
    onTabClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        tabs.forEach { tab ->
            val selected = selectedRoute == tab.route ||
                (tab.route == Routes.DASHBOARD && selectedRoute == Routes.BATTERY)
            NavigationBarItem(
                selected = selected,
                onClick = { onTabClick(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
fun SolarSyncNavGraph(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.route != Routes.DEBUG

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                SolarBottomBar(
                    selectedRoute = currentDestination?.route,
                    onTabClick = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onNavigateToHeartRate = { navController.navigate(Routes.HEART_RATE) },
                    onNavigateToSteps = { navController.navigate(Routes.STEPS) },
                    onNavigateToBattery = { navController.navigate(Routes.BATTERY) },
                    onNavigateToHistory = { navController.navigate(Routes.HISTORY) },
                    onNavigateToDebug = { navController.navigate(Routes.DEBUG) }
                )
            }
            composable(Routes.HEART_RATE) { HeartRateScreen() }
            composable(Routes.STEPS) { StepsScreen() }
            composable(Routes.BATTERY) { BatteryScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.DEBUG) { DebugScreen(onBack = { navController.popBackStack() }) }
        }
    }
}
