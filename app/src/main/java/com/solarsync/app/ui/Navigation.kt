package com.solarsync.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.solarsync.app.ui.components.PopBorder
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavBackStackEntry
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
    const val HEALTH = "health"
    const val WATCH = "watch"
    const val AUTOMATION = "automation"
    const val ALARMS = "alarms"
    const val CAMERA = "camera"
    const val DAY_DETAIL = "day/{date}"

    fun dayDetail(date: LocalDate) = "day/$date"
}

private data class TopLevelTab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TopLevelTab(Routes.DASHBOARD, "Today", Icons.Rounded.WbSunny),
    TopLevelTab(Routes.HEALTH, "Health", Icons.Rounded.Favorite),
    TopLevelTab(Routes.TRENDS, "Trends", Icons.Rounded.Timeline),
    TopLevelTab(Routes.WATCH, "Watch", Icons.Rounded.Watch)
)

private val tabRoutes = tabs.map { it.route }.toSet()

/**
 * Switches to a tab. Today is the start destination: going there always pops back to it, so
 * the screens opened from another tab are never restored on top of it. Re-selecting the
 * current tab returns to that tab's first screen.
 */
internal fun NavHostController.selectTab(route: String, currentTab: String) {
    if (route == Routes.DASHBOARD) {
        popBackStack(Routes.DASHBOARD, inclusive = false)
        return
    }
    if (route == currentTab) {
        popBackStack(route, inclusive = false)
        return
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Opens a screen inside the current tab. Ignored while a transition is running, so a double tap opens it once. */
internal fun NavHostController.open(entry: NavBackStackEntry, route: String) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) navigate(route) { launchSingleTop = true }
}

/** Goes back from [entry]. Ignored unless [entry] is the resumed top screen, so a double tap never empties the stack. */
internal fun NavHostController.back(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED && previousBackStackEntry != null) popBackStack()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SolarBottomBar(
    selectedTab: String,
    onTabClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.outlineVariant
    ShortNavigationBar(
        modifier = modifier.drawBehind {
            drawLine(ink, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = PopBorder.toPx())
        },
        containerColor = MaterialTheme.colorScheme.background
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == selectedTab
            ShortNavigationBarItem(
                selected = selected,
                onClick = { onTabClick(tab.route) },
                // Icons only; the name is still read out by screen readers.
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = null,
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                    selectedTextColorTopIconPosition = MaterialTheme.colorScheme.onSurface,
                    selectedIndicatorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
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
    // The tab whose screens are showing: set by the last tab root shown, kept while screens opened from it show.
    var currentTab by rememberSaveable { mutableStateOf(Routes.DASHBOARD) }
    LaunchedEffect(currentDestination?.route) {
        currentDestination?.route?.takeIf { it in tabRoutes }?.let { currentTab = it }
    }
    val showBottomBar = currentDestination?.route != Routes.DEBUG && currentDestination?.route != Routes.SETTINGS &&
        currentDestination?.route != Routes.CONNECTION_HEALTH && currentDestination?.route != Routes.CAMERA

    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    // A screen grows in slightly as it fades in, as if opened from the tile that was tapped.
    val enter = fadeIn(effectsSpec) + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.94f)
    val exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                SolarBottomBar(
                    selectedTab = currentTab,
                    onTabClick = { route -> navController.selectTab(route, currentTab) }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            // Fade and a slight zoom in; the system animation scale applies to these automatically.
            enterTransition = { enter },
            exitTransition = { exit },
            popEnterTransition = { enter },
            popExitTransition = { exit },
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Routes.DASHBOARD) { entry ->
                DashboardScreen(
                    onNavigateToHeartRate = { navController.open(entry, Routes.HEART_RATE) },
                    onNavigateToSteps = { navController.open(entry, Routes.STEPS) },
                    onNavigateToWorkouts = { navController.open(entry, Routes.WORKOUTS) },
                    onNavigateToSettings = { navController.open(entry, Routes.SETTINGS) },
                    onNavigateToDebug = { navController.open(entry, Routes.DEBUG) },
                    onNavigateToHealth = { navController.open(entry, Routes.CONNECTION_HEALTH) },
                    onNavigateToSleep = { navController.open(entry, Routes.SLEEP) }
                )
            }
            composable(Routes.HEALTH) { entry ->
                HealthScreen(
                    onOpenHeart = { navController.open(entry, Routes.HEART_RATE) },
                    onOpenSteps = { navController.open(entry, Routes.STEPS) },
                    onOpenSleep = { navController.open(entry, Routes.SLEEP) },
                    onOpenWorkouts = { navController.open(entry, Routes.WORKOUTS) }
                )
            }
            composable(Routes.ALARMS) { entry -> AlarmsScreen(onBack = { navController.back(entry) }) }
            composable(Routes.AUTOMATION) { entry -> AutomationScreen(onBack = { navController.back(entry) }) }
            composable(Routes.WATCH) { entry ->
                WatchScreen(
                    onOpenHealth = { navController.open(entry, Routes.CONNECTION_HEALTH) },
                    onOpenCamera = { navController.open(entry, Routes.CAMERA) },
                    onOpenAlarms = { navController.open(entry, Routes.ALARMS) },
                    onOpenAutomation = { navController.open(entry, Routes.AUTOMATION) },
                    onOpenBattery = { navController.open(entry, Routes.BATTERY) },
                    onOpenSettings = { navController.open(entry, Routes.SETTINGS) }
                )
            }
            composable(Routes.CAMERA) { entry -> CameraRemoteScreen(onBack = { navController.back(entry) }) }
            composable(Routes.HEART_RATE) { entry -> HeartRateScreen(onBack = { navController.back(entry) }) }
            composable(Routes.STEPS) { entry -> StepsScreen(onBack = { navController.back(entry) }) }
            composable(Routes.BATTERY) { entry -> BatteryScreen(onBack = { navController.back(entry) }) }
            composable(Routes.TRENDS) { entry ->
                TrendsScreen(onNavigateToDay = { navController.open(entry, Routes.dayDetail(it)) })
            }
            composable(Routes.WORKOUTS) { entry -> WorkoutsScreen(onBack = { navController.back(entry) }) }
            composable(Routes.SLEEP) { entry -> SleepScreen(onBack = { navController.back(entry) }) }
            composable(
                Routes.DAY_DETAIL,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { entry -> DayDetailScreen(onBack = { navController.back(entry) }) }
            composable(Routes.SETTINGS) { entry ->
                SettingsScreen(
                    onBack = { navController.back(entry) },
                    onOpenDebug = { navController.open(entry, Routes.DEBUG) },
                    onOpenHealth = { navController.open(entry, Routes.CONNECTION_HEALTH) },
                    onOpenAutomation = { navController.open(entry, Routes.AUTOMATION) }
                )
            }
            composable(Routes.CONNECTION_HEALTH) { entry -> ConnectionHealthScreen(onBack = { navController.back(entry) }) }
            composable(Routes.DEBUG) { entry -> DebugScreen(onBack = { navController.back(entry) }) }
        }
    }
}
