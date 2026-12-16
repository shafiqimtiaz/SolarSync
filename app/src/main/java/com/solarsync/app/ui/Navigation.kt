@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.solarsync.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarsync.app.ui.theme.LocalSpotlight
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.solarsync.app.ui.components.LocalNavAnimatedScope
import com.solarsync.app.ui.components.LocalSharedTransitionScope
import com.solarsync.app.ui.components.morphFrom
import com.solarsync.app.ui.components.morphShape
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import com.solarsync.app.ui.screens.*
import com.solarsync.app.viewmodel.DashboardViewModel
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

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
}

private data class TopLevelTab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TopLevelTab(Routes.DASHBOARD, "Today", Icons.Outlined.Home),
    TopLevelTab(Routes.HEALTH, "Health", Icons.Outlined.FavoriteBorder),
    TopLevelTab(Routes.TRENDS, "Trends", Icons.Outlined.Timeline),
    TopLevelTab(Routes.WATCH, "Watch", Icons.Outlined.Watch)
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

/**
 * The tab bar, after the Daylight mockup: a full-width graphite pill of outline icons, the current tab an accent
 * pill with its icon and name that springs wider as it is chosen.
 */
@Composable
fun SolarBottomBar(
    selectedTab: String,
    onTabClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spot = LocalSpotlight.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .height(56.dp)
            .clip(CircleShape)
            .background(spot.navBar)
            .padding(6.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == selectedTab
            val grow by animateFloatAsState(if (selected) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "tab")
            val fill by animateColorAsState(
                if (selected) spot.navAccent else Color.Transparent,
                MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "tabFill"
            )
            val content by animateColorAsState(
                if (selected) spot.onNavAccent else spot.navMuted,
                MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "tabContent"
            )
            Box(
                modifier = Modifier
                    .weight(1f + 1.2f * grow.coerceAtLeast(0f))
                    .fillMaxHeight()
                    .clip(morphShape(selected, selectedPercent = 50f, restPercent = 22f))
                    .background(fill)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onTabClick(tab.route) }),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        tab.icon,
                        contentDescription = if (selected) null else tab.label,
                        tint = content,
                        modifier = Modifier.size(22.dp)
                    )
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                            expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec())
                    ) {
                        Text(
                            tab.label,
                            modifier = Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = content,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * A tab's root screen that can be swiped sideways to the neighbouring tab. The screen follows the finger with
 * resistance; past [SWIPE_DISTANCE] or a quick fling it moves on, otherwise it springs back. Drags that a child
 * already handles (chart scrubbing, scrolling rows) never reach this, and vertical scrolling is left alone.
 */
@Composable
internal fun TabSwipe(route: String, onSwipe: (String) -> Unit, content: @Composable () -> Unit) {
    val index = tabs.indexOfFirst { it.route == route }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val distance = with(density) { SWIPE_DISTANCE.toPx() }
    val fling = with(density) { SWIPE_VELOCITY.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val settle = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(index, rtl) {
                val tracker = VelocityTracker()
                var total = 0f
                fun neighbour(dx: Float): Int = index + if ((dx < 0) != rtl) 1 else -1
                detectHorizontalDragGestures(
                    onDragStart = {
                        total = 0f
                        tracker.resetTracking()
                    },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        total += dx
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val resistance = if (neighbour(total) in tabs.indices) 0.35f else 0.12f
                        scope.launch { offset.snapTo(total * resistance) }
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().x
                        val target = neighbour(total)
                        val far = abs(total) > distance || (abs(velocity) > fling && sign(velocity) == sign(total))
                        if (far && target in tabs.indices) onSwipe(tabs[target].route)
                        scope.launch { offset.animateTo(0f, settle) }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f, settle) } }
                )
            }
            .graphicsLayer { translationX = offset.value }
    ) { content() }
}

private val SWIPE_DISTANCE = 96.dp
private val SWIPE_VELOCITY = 700.dp

/** Where [route] sits in the tab bar, or -1. */
private fun tabIndex(route: String?): Int = tabs.indexOfFirst { it.route == route }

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
    // Between tabs: the new one slides in from the side it sits on in the bar, as a swipe would bring it. Into a
    // screen: it slides in on the expressive spring while the one behind drifts back; going back reverses that.
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDirection(): Int =
        if (tabIndex(targetState.destination.route) > tabIndex(initialState.destination.route)) forward else -forward
    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnter() =
        slideInHorizontally(spatial) { tabDirection() * it / 3 } + fadeIn(effects)
    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabExit() =
        slideOutHorizontally(spatial) { -tabDirection() * it / 3 } + fadeOut(motion.fastEffectsSpec())
    val pushEnter = slideInHorizontally(spatial) { it / 3 } + fadeIn(effects)
    val pushExit = slideOutHorizontally(spatial) { -it / 8 } + fadeOut(motion.fastEffectsSpec())
    val popEnter = slideInHorizontally(spatial) { -it / 8 } + fadeIn(effects)
    val popExit = slideOutHorizontally(spatial) { it / 3 } + fadeOut(motion.fastEffectsSpec())
    fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
        initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes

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
        SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            // The system animation scale applies to these automatically.
            enterTransition = { if (betweenTabs()) tabEnter() else pushEnter },
            exitTransition = { if (betweenTabs()) tabExit() else pushExit },
            popEnterTransition = { if (betweenTabs()) tabEnter() else popEnter },
            popExitTransition = { if (betweenTabs()) tabExit() else popExit },
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            val swipeTo: (String) -> Unit = { route -> navController.selectTab(route, currentTab) }
            composable(Routes.DASHBOARD) { entry ->
                CompositionLocalProvider(LocalNavAnimatedScope provides this) {
                TabSwipe(Routes.DASHBOARD, swipeTo) {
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
                }
            }
            composable(Routes.HEALTH) { entry ->
                TabSwipe(Routes.HEALTH, swipeTo) {
                HealthScreen(
                    onOpenHeart = { navController.open(entry, Routes.HEART_RATE) },
                    onOpenSteps = { navController.open(entry, Routes.STEPS) },
                    onOpenSleep = { navController.open(entry, Routes.SLEEP) },
                    onOpenWorkouts = { navController.open(entry, Routes.WORKOUTS) }
                )
                }
            }
            composable(Routes.ALARMS) { entry -> AlarmsScreen(onBack = { navController.back(entry) }) }
            composable(Routes.AUTOMATION) { entry -> AutomationScreen(onBack = { navController.back(entry) }) }
            composable(Routes.WATCH) { entry ->
                TabSwipe(Routes.WATCH, swipeTo) {
                WatchScreen(
                    onOpenHealth = { navController.open(entry, Routes.CONNECTION_HEALTH) },
                    onOpenCamera = { navController.open(entry, Routes.CAMERA) },
                    onOpenAutomation = { navController.open(entry, Routes.AUTOMATION) },
                    onOpenBattery = { navController.open(entry, Routes.BATTERY) },
                    onOpenSettings = { navController.open(entry, Routes.SETTINGS) }
                )
                }
            }
            composable(Routes.CAMERA) { entry -> CameraRemoteScreen(onBack = { navController.back(entry) }) }
            composable(Routes.HEART_RATE) { entry -> MorphTarget("heart") { HeartRateScreen(onBack = { navController.back(entry) }) } }
            composable(Routes.STEPS) { entry -> MorphTarget("steps") { StepsScreen(onBack = { navController.back(entry) }) } }
            composable(Routes.BATTERY) { entry -> BatteryScreen(onBack = { navController.back(entry) }) }
            composable(Routes.TRENDS) { entry ->
                TabSwipe(Routes.TRENDS, swipeTo) {
                    // A calendar day opens on Today, the one place a day is shown in full.
                    TrendsScreen(onNavigateToDay = { date ->
                        navController.getBackStackEntry(Routes.DASHBOARD).savedStateHandle[DashboardViewModel.PICKED_DATE] = date.toString()
                        navController.selectTab(Routes.DASHBOARD, currentTab)
                    })
                }
            }
            composable(Routes.WORKOUTS) { entry -> WorkoutsScreen(onBack = { navController.back(entry) }) }
            composable(Routes.SLEEP) { entry -> MorphTarget("sleep") { SleepScreen(onBack = { navController.back(entry) }) } }
            composable(Routes.SETTINGS) { entry ->
                SettingsScreen(
                    onBack = { navController.back(entry) },
                    onOpenDebug = { navController.open(entry, Routes.DEBUG) },
                    onOpenHealth = { navController.open(entry, Routes.CONNECTION_HEALTH) },
                    onOpenAutomation = { navController.open(entry, Routes.AUTOMATION) },
                    onOpenAlarms = { navController.open(entry, Routes.ALARMS) }
                )
            }
            composable(Routes.CONNECTION_HEALTH) { entry -> ConnectionHealthScreen(onBack = { navController.back(entry) }) }
            composable(Routes.DEBUG) { entry -> DebugScreen(onBack = { navController.back(entry) }) }
        }
        }
        }
    }
}

/** A detail screen that a Today card grows into; see [morphFrom]. */
@Composable
private fun AnimatedContentScope.MorphTarget(key: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedScope provides this) {
        Box(
            Modifier
                .morphFrom(key)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) { content() }
    }
}
