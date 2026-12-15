@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.solarsync.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.Daylight
import com.solarsync.app.ui.theme.LocalDarkTheme
import com.solarsync.app.ui.theme.Spotlight
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.unit.IntOffset
import androidx.graphics.shapes.Morph
import com.solarsync.app.ui.components.MorphShape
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

/** Spotlight's tab indicator morphs from a soft cookie to a circle. */
private val tabMorph = Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Circle)

/**
 * The tab bar: a floating pill. Dark theme (Spotlight): icons on graphite, the current tab a yellow disc.
 * Light theme (Daylight): names on black, the current tab an orange pill.
 */
@Composable
fun SolarBottomBar(
    selectedTab: String,
    onTabClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = LocalDarkTheme.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = if (dark) 54.dp else 20.dp, vertical = 10.dp)
            .selectableGroup(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (dark) 60.dp else 56.dp)
                .clip(CircleShape)
                .background(if (dark) Spotlight.NavBar else Daylight.Ink)
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = tab.route == selectedTab
                val item = Modifier
                    .clip(CircleShape)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onTabClick(tab.route) })
                // The indicator springs in: it grows from a cookie into the final disc or pill as the tab is chosen.
                val shown by animateFloatAsState(if (selected) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "tab")
                val fill by animateColorAsState(
                    if (selected) (if (dark) Spotlight.Yellow else Daylight.Orange) else Color.Transparent,
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "tabFill"
                )
                val content by animateColorAsState(
                    when {
                        !selected -> if (dark) Spotlight.Muted else Daylight.HeroMuted
                        dark -> Spotlight.Ground
                        else -> Color.White
                    },
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "tabContent"
                )
                if (dark) {
                    Box(
                        modifier = item
                            .size(48.dp)
                            .background(fill, MorphShape(tabMorph, shown.coerceIn(0f, 1f))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(tab.icon, contentDescription = tab.label, tint = content, modifier = Modifier.size(22.dp))
                    }
                } else {
                    Box(
                        modifier = item
                            .weight(1f + 0.3f * shown.coerceAtLeast(0f))
                            .fillMaxHeight()
                            .background(fill, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = content,
                            maxLines = 1
                        )
                    }
                }
            }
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

    val motion = MaterialTheme.motionScheme
    val effects = motion.defaultEffectsSpec<Float>()
    val spatial = motion.defaultSpatialSpec<IntOffset>()
    // Between tabs: a fade-through with a slight zoom. Into a screen: it slides in on the expressive spring
    // while the one behind drifts back; going back reverses that.
    val tabEnter = fadeIn(effects) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f)
    val tabExit = fadeOut(motion.fastEffectsSpec())
    val pushEnter = slideInHorizontally(spatial) { it / 3 } + fadeIn(effects)
    val pushExit = slideOutHorizontally(spatial) { -it / 8 } + fadeOut(motion.fastEffectsSpec())
    val popEnter = slideInHorizontally(spatial) { -it / 8 } + fadeIn(effects)
    val popExit = slideOutHorizontally(spatial) { it / 3 } + fadeOut(motion.fastEffectsSpec())
    fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
        initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes

    Scaffold(
        // Today paints its own ground; the strip behind the floating tab bar matches it there.
        containerColor = if (currentDestination?.route == Routes.DASHBOARD) homeGround() else MaterialTheme.colorScheme.background,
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
            // The system animation scale applies to these automatically.
            enterTransition = { if (betweenTabs()) tabEnter else pushEnter },
            exitTransition = { if (betweenTabs()) tabExit else pushExit },
            popEnterTransition = { if (betweenTabs()) tabEnter else popEnter },
            popExitTransition = { if (betweenTabs()) tabExit else popExit },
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
