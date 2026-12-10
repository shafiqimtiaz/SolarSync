package com.solarsync.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Timeline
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.solarsync.app.ui.screens.*
import java.time.LocalDate

object Routes {
    const val DASHBOARD = "dashboard"
    const val HEART_RATE = "heart_rate"
    const val STEPS = "steps"
    const val BATTERY = "battery"
    const val TRENDS = "trends"
    const val WORKOUTS = "workouts"
    const val SLEEP = "sleep"
    const val SETTINGS = "settings"
    const val DEBUG = "debug"
    const val CONNECTION_HEALTH = "connection_health"
    const val MORE = "more"
    const val WATCH = "watch"
    const val INSIGHTS = "insights"
    const val AUTOMATION = "automation"
    const val ALARMS = "alarms"
    const val CAMERA = "camera"
    const val DAY_DETAIL = "day/{date}"

    fun dayDetail(date: LocalDate) = "day/$date"
}

/** [alsoSelects] are screens that open from this tab; the tab stays selected while they show. */
private data class TopLevelTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val alsoSelects: Set<String> = emptySet()
) {
    fun isSelected(route: String?): Boolean = route == this.route || route in alsoSelects
}

private val tabs = listOf(
    TopLevelTab(Routes.DASHBOARD, "Today", Icons.Rounded.WbSunny, setOf(Routes.BATTERY)),
    TopLevelTab(Routes.HEART_RATE, "Heart", Icons.Rounded.Favorite),
    TopLevelTab(Routes.STEPS, "Steps", Icons.AutoMirrored.Rounded.DirectionsWalk),
    TopLevelTab(Routes.TRENDS, "Trends", Icons.Rounded.Timeline, setOf(Routes.DAY_DETAIL)),
    TopLevelTab(
        Routes.MORE, "More", Icons.Rounded.MoreHoriz,
        setOf(Routes.WATCH, Routes.INSIGHTS, Routes.WORKOUTS, Routes.AUTOMATION, Routes.ALARMS, Routes.CAMERA)
    )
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
            val selected = tab.isSelected(selectedRoute)
            NavigationBarItem(
                selected = selected,
                onClick = { onTabClick(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
    val showBottomBar = currentDestination?.route != Routes.DEBUG && currentDestination?.route != Routes.SETTINGS &&
        currentDestination?.route != Routes.CONNECTION_HEALTH && currentDestination?.route != Routes.CAMERA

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
            // Short cross-fades only; the system animation scale applies to these automatically.
            enterTransition = { fadeIn(tween(120, delayMillis = 80)) },
            exitTransition = { fadeOut(tween(80)) },
            popEnterTransition = { fadeIn(tween(120, delayMillis = 80)) },
            popExitTransition = { fadeOut(tween(80)) },
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onNavigateToHeartRate = { navController.navigate(Routes.HEART_RATE) },
                    onNavigateToSteps = { navController.navigate(Routes.STEPS) },
                    onNavigateToBattery = { navController.navigate(Routes.BATTERY) },
                    onNavigateToWorkouts = { navController.navigate(Routes.WORKOUTS) },
                    onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                    onNavigateToDebug = { navController.navigate(Routes.DEBUG) },
                    onNavigateToHealth = { navController.navigate(Routes.CONNECTION_HEALTH) },
                    onNavigateToSleep = { navController.navigate(Routes.SLEEP) }
                )
            }
            composable(Routes.MORE) {
                MoreScreen(
                    onOpenWatch = { navController.navigate(Routes.WATCH) },
                    onOpenInsights = { navController.navigate(Routes.INSIGHTS) },
                    onOpenWorkouts = { navController.navigate(Routes.WORKOUTS) },
                    onOpenBattery = { navController.navigate(Routes.BATTERY) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenHealth = { navController.navigate(Routes.CONNECTION_HEALTH) },
                    onOpenDebug = { navController.navigate(Routes.DEBUG) },
                    onOpenAutomation = { navController.navigate(Routes.AUTOMATION) },
                    onOpenAlarms = { navController.navigate(Routes.ALARMS) }
                )
            }
            composable(Routes.ALARMS) { AlarmsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.AUTOMATION) { AutomationScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.WATCH) {
                WatchScreen(
                    onBack = { navController.popBackStack() },
                    onOpenHealth = { navController.navigate(Routes.CONNECTION_HEALTH) },
                    onOpenCamera = { navController.navigate(Routes.CAMERA) }
                )
            }
            composable(Routes.CAMERA) { CameraRemoteScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.INSIGHTS) { InsightsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.HEART_RATE) { HeartRateScreen() }
            composable(Routes.STEPS) { StepsScreen() }
            composable(Routes.BATTERY) { BatteryScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.TRENDS) {
                TrendsScreen(
                    onNavigateToDay = { navController.navigate(Routes.dayDetail(it)) },
                    onNavigateToWorkouts = { navController.navigate(Routes.WORKOUTS) }
                )
            }
            composable(Routes.WORKOUTS) { WorkoutsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.SLEEP) { SleepScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.DAY_DETAIL,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { DayDetailScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDebug = { navController.navigate(Routes.DEBUG) },
                    onOpenHealth = { navController.navigate(Routes.CONNECTION_HEALTH) },
                    onOpenAutomation = { navController.navigate(Routes.AUTOMATION) }
                )
            }
            composable(Routes.CONNECTION_HEALTH) { ConnectionHealthScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.DEBUG) { DebugScreen(onBack = { navController.popBackStack() }) }
        }
    }
}
