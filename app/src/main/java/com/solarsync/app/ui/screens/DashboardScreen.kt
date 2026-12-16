package com.solarsync.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.roundToInt
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.R
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.describe
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.SLEEP_GOAL_MIN
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.domain.barChartDescription
import com.solarsync.app.domain.caloriesKcal
import com.solarsync.app.domain.compactDuration
import com.solarsync.app.domain.distanceText
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.filledSegments
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.goalProgress
import com.solarsync.app.domain.greeting
import com.solarsync.app.domain.nextAlarm
import com.solarsync.app.domain.nextAlarmText
import com.solarsync.app.domain.nightEndingOn
import com.solarsync.app.domain.recentBpm
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.domain.todayInsight
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.*
import com.solarsync.app.viewmodel.DashboardViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val ACTIVE_MINUTES_GOAL = 30

@Composable
fun DashboardScreen(
    onNavigateToHeartRate: () -> Unit,
    onNavigateToSteps: () -> Unit,
    onNavigateToWorkouts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDebug: () -> Unit,
    onNavigateToHealth: () -> Unit,
    onNavigateToSleep: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshHealth() }
    val showHealthBanner by viewModel.showHealthBanner.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val batteryLevel by viewModel.batteryLevel.collectAsStateWithLifecycle()
    val todayStats by viewModel.todayStats.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val heart by viewModel.dayHeart.collectAsStateWithLifecycle()
    val todaySummary by viewModel.todaySummary.collectAsStateWithLifecycle()
    val workouts by viewModel.todayWorkouts.collectAsStateWithLifecycle()
    val stepGoal by viewModel.stepGoal.collectAsStateWithLifecycle()
    val heightCm by viewModel.heightCm.collectAsStateWithLifecycle()
    val weightKg by viewModel.weightKg.collectAsStateWithLifecycle()
    val metric by viewModel.metric.collectAsStateWithLifecycle()
    val lastSyncMs by viewModel.lastSyncMs.collectAsStateWithLifecycle()
    val syncIntervalMin by viewModel.syncIntervalMin.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val nights by viewModel.nights.collectAsStateWithLifecycle()
    val daysWithData by viewModel.daysWithData.collectAsStateWithLifecycle()
    val stepStreak by viewModel.stepStreak.collectAsStateWithLifecycle()
    val sleepStreak by viewModel.sleepStreak.collectAsStateWithLifecycle()
    val sleepGoal by viewModel.sleepGoalMin.collectAsStateWithLifecycle()
    val goalCelebratedOn by viewModel.goalCelebratedOn.collectAsStateWithLifecycle()

    val savedDevice by viewModel.savedDevice.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    var showPicker by rememberSaveable { mutableStateOf(false) }

    if (showPicker) {
        DevicePickerSheet(
            devices = discoveredDevices,
            isScanning = connectionState is ConnectionState.Scanning,
            errorMessage = (connectionState as? ConnectionState.Error)?.message,
            onSelect = { device ->
                showPicker = false
                viewModel.connectToDevice(device.address, device.name)
            },
            onRescan = { viewModel.startScan() },
            onDismiss = {
                showPicker = false
                viewModel.stopScan()
            }
        )
    }

    DashboardContent(
        connectionState = connectionState,
        deviceLabel = savedDevice?.name ?: savedDevice?.address ?: "Haylou Solar LS05",
        hasSavedDevice = savedDevice != null,
        batteryLevel = batteryLevel,
        isSyncing = isSyncing,
        stats = todayStats,
        activeMinutes = todaySummary?.activeMinutes ?: 0,
        restingHeartRate = todaySummary?.restingHeartRate ?: 0,
        heart = heart,
        night = nightEndingOn(nights, selectedDate),
        today = today,
        date = selectedDate,
        onSelectDate = viewModel::selectDate,
        daysWithData = daysWithData,
        workouts = workouts,
        stepGoal = stepGoal,
        heightCm = heightCm,
        weightKg = weightKg,
        metric = metric,
        lastSyncMs = lastSyncMs,
        syncIntervalMin = syncIntervalMin,
        alarms = alarms,
        stepStreak = stepStreak,
        sleepStreak = sleepStreak,
        sleepGoalMin = sleepGoal,
        goalCelebratedOn = goalCelebratedOn,
        onGoalCelebrated = viewModel::markGoalCelebrated,
        onConnectClick = {
            if (savedDevice != null) {
                viewModel.connectSaved()
            } else {
                showPicker = true
                viewModel.startScan()
            }
        },
        onDisconnectClick = { viewModel.disconnect() },
        onForgetClick = { viewModel.forgetDevice() },
        onSyncClick = { viewModel.syncAllData() },
        onNavigateToHeartRate = onNavigateToHeartRate,
        onNavigateToSteps = onNavigateToSteps,
        onNavigateToWorkouts = onNavigateToWorkouts,
        onNavigateToSleep = onNavigateToSleep,
        onNavigateToSettings = onNavigateToSettings,
        onNavigateToDebug = onNavigateToDebug,
        showHealthBanner = showHealthBanner,
        onFixHealth = onNavigateToHealth,
        onDismissHealthBanner = viewModel::dismissHealthBanner
    )
}


/** What both home designs show: one day's numbers plus the watch and the callbacks. */
private class Home(
    val isConnected: Boolean,
    val isLinked: Boolean,
    val isBusy: Boolean,
    val statusColor: Color,
    val watchLabel: String,
    val batteryLevel: Int?,
    val today: LocalDate,
    val date: LocalDate,
    val hour: Int,
    val stats: TodayStats,
    val activeMinutes: Int,
    val restingHeartRate: Int,
    val heart: List<HeartRateEntity>,
    val live: Boolean,
    val night: SleepNight?,
    val workouts: List<WorkoutEntity>,
    val stepGoal: Int,
    val distance: Pair<String, String>,
    val kcal: Int,
    val syncLine: String,
    /** The last sync is more than two intervals old. */
    val syncStale: Boolean,
    val onWatchClick: () -> Unit,
    val watchMenu: @Composable () -> Unit,
    val onSelectDate: (LocalDate) -> Unit,
    val daysWithData: Set<LocalDate>,
    val onHeart: () -> Unit,
    val onSteps: () -> Unit,
    val onWorkouts: () -> Unit,
    val onSleep: () -> Unit,
    val onSettings: () -> Unit,
    val stepStreak: Int,
    val sleepStreak: Int,
    val sleepGoalMin: Int,
    /** Today's steps just reached the goal and it has not been celebrated yet today. */
    val celebrateGoal: Boolean,
    val onGoalCelebrated: () -> Unit
) {
    val isToday get() = date == today
    val bpm: Int? get() = heart.lastOrNull()?.bpm
}

@Composable
fun DashboardContent(
    connectionState: ConnectionState,
    deviceLabel: String,
    hasSavedDevice: Boolean,
    batteryLevel: Int?,
    isSyncing: Boolean,
    /** Null while the day's numbers are still loading. */
    stats: TodayStats?,
    activeMinutes: Int,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onForgetClick: () -> Unit,
    onSyncClick: () -> Unit,
    onNavigateToHeartRate: () -> Unit,
    onNavigateToSteps: () -> Unit,
    onNavigateToWorkouts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDebug: () -> Unit,
    onNavigateToSleep: () -> Unit = {},
    modifier: Modifier = Modifier,
    hour: Int = LocalTime.now().hour,
    today: LocalDate = LocalDate.now(),
    /** The day shown; [today] unless one was picked. */
    date: LocalDate = today,
    onSelectDate: (LocalDate) -> Unit = {},
    /** Days on the strip that have synced data; they get a dot. */
    daysWithData: Set<LocalDate> = emptySet(),
    stepGoal: Int = 8000,
    restingHeartRate: Int = 0,
    heart: List<HeartRateEntity> = emptyList(),
    night: SleepNight? = null,
    workouts: List<WorkoutEntity> = emptyList(),
    heightCm: Int = 170,
    weightKg: Int = 70,
    metric: Boolean = true,
    lastSyncMs: Long = 0L,
    syncIntervalMin: Int = 30,
    alarms: List<AlarmSlot> = emptyList(),
    /** Days in a row at the step goal and nights in a row at the sleep goal. */
    stepStreak: Int = 0,
    sleepStreak: Int = 0,
    sleepGoalMin: Int = SLEEP_GOAL_MIN,
    goalCelebratedOn: String? = today.toString(),
    onGoalCelebrated: (LocalDate) -> Unit = {},
    /** The clock behind "synced …" and the live heart dot; tests pass a fixed one. */
    nowProvider: () -> Long = System::currentTimeMillis,
    showHealthBanner: Boolean = false,
    onFixHealth: () -> Unit = {},
    onDismissHealthBanner: () -> Unit = {}
) {
    val isConnected = connectionState is ConnectionState.Connected
    val isLinked = isConnected || connectionState is ConnectionState.ConnectedUnknownProtocol
    val isBusy = connectionState is ConnectionState.Connecting || connectionState is ConnectionState.Reconnecting
    val isLoading = stats == null
    val shown = stats ?: EMPTY_STATS
    val anyData = shown.totalSteps > 0 || heart.isNotEmpty() || night != null || workouts.isNotEmpty()
    // A picked day with nothing on it still shows its (empty) cards; only an empty today asks to connect.
    val showCards = !isLoading && (anyData || date != today)
    val spot = LocalSpotlight.current

    val nowMs by produceState(nowProvider()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = nowProvider()
        }
    }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val home = Home(
        isConnected = isConnected,
        isLinked = isLinked,
        isBusy = isBusy,
        statusColor = when {
            isLinked -> spot.live
            isBusy -> WarnColor
            else -> Color(0xFFB0B8C4)
        },
        watchLabel = when {
            isLinked -> deviceLabel
            isBusy -> "Connecting..."
            else -> "Tap to connect"
        },
        batteryLevel = if (isLinked) batteryLevel else null,
        today = today,
        date = date,
        hour = hour,
        stats = shown,
        activeMinutes = activeMinutes,
        restingHeartRate = restingHeartRate,
        heart = heart,
        live = isConnected && date == today && heart.lastOrNull()?.let { nowMs - it.timestamp < LIVE_MS } == true,
        night = night,
        workouts = workouts,
        stepGoal = stepGoal,
        distance = distanceText(shown.totalSteps, heightCm, metric),
        kcal = caloriesKcal(shown.totalSteps, weightKg),
        syncLine = when {
            isSyncing -> "syncing…"
            lastSyncMs > 0L -> "synced ${relativeTimeText(nowMs, lastSyncMs)}"
            isConnected -> "pull down to sync"
            else -> "not connected"
        },
        syncStale = !isSyncing && lastSyncMs > 0L && nowMs - lastSyncMs > 2 * syncIntervalMin * 60_000L,
        onWatchClick = { if (isLinked || isBusy) menuOpen = true else onConnectClick() },
        watchMenu = {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(if (isLinked) "Disconnect" else "Cancel") },
                    onClick = {
                        menuOpen = false
                        onDisconnectClick()
                    }
                )
            }
        },
        onSelectDate = onSelectDate,
        daysWithData = daysWithData,
        onHeart = onNavigateToHeartRate,
        onSteps = onNavigateToSteps,
        onWorkouts = onNavigateToWorkouts,
        onSleep = onNavigateToSleep,
        onSettings = onNavigateToSettings,
        stepStreak = stepStreak,
        sleepStreak = sleepStreak,
        sleepGoalMin = sleepGoalMin,
        celebrateGoal = date == today && shown.totalSteps >= stepGoal && goalCelebratedOn != today.toString(),
        onGoalCelebrated = { onGoalCelebrated(today) }
    )

    SyncRefreshBox(isSyncing = isSyncing, enabled = isConnected, onSync = onSyncClick, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(spot.ground),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            spotlightHeader(home)
            item {
                Banners(
                    connectionState = connectionState,
                    deviceLabel = deviceLabel,
                    onDisconnectClick = onDisconnectClick,
                    onNavigateToDebug = onNavigateToDebug,
                    showHealthBanner = showHealthBanner,
                    onFixHealth = onFixHealth,
                    onDismissHealthBanner = onDismissHealthBanner,
                    alarms = alarms,
                    nowProvider = nowProvider,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
            if (showCards) {
                spotlightCards(home)
            } else if (!isLoading) {
                item {
                    EmptyDashboard(
                        isLinked = isLinked,
                        isBusy = isBusy,
                        hasSavedDevice = hasSavedDevice,
                        onConnectClick = onConnectClick,
                        onForgetClick = onForgetClick,
                        modifier = Modifier.padding(horizontal = ScreenGutter, vertical = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Banners(
    connectionState: ConnectionState,
    deviceLabel: String,
    onDisconnectClick: () -> Unit,
    onNavigateToDebug: () -> Unit,
    showHealthBanner: Boolean,
    onFixHealth: () -> Unit,
    onDismissHealthBanner: () -> Unit,
    alarms: List<AlarmSlot>,
    nowProvider: () -> Long,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(4.dp))
        when (connectionState) {
            is ConnectionState.Reconnecting, ConnectionState.Connecting -> StatusBanner(
                text = if (connectionState is ConnectionState.Reconnecting) connectionState.describe() else "Connecting to $deviceLabel...",
                tone = WarnColor,
                actionLabel = "Cancel",
                onAction = onDisconnectClick
            )
            is ConnectionState.ConnectedUnknownProtocol -> StatusBanner(
                text = "Unknown watch protocol",
                tone = SleepColor,
                actionLabel = "Open Debug",
                onAction = onNavigateToDebug
            )
            is ConnectionState.Error -> StatusBanner(
                text = connectionState.message,
                tone = MaterialTheme.colorScheme.error
            )
            else -> Unit
        }
        if (showHealthBanner) {
            StatusBanner(
                text = "Background connection at risk",
                tone = WarnColor,
                actionLabel = "Fix",
                onAction = onFixHealth,
                onDismiss = onDismissHealthBanner
            )
        }
        if (alarms.any { it.enabled }) {
            NextAlarmText(alarms, Modifier.fillMaxWidth(), nowProvider)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Spotlight
// ---------------------------------------------------------------------------------------------

private fun LazyListScope.spotlightHeader(home: Home) {
    item(key = "spot-header") {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(spot.tile)
                    .clickable(role = Role.Button, onClickLabel = "Open settings", onClick = home.onSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = spot.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(greeting(home.hour), style = homeText(12, FontWeight.Medium), color = spot.muted, maxLines = 1)
                Text(
                    LONG_DATE.format(home.date),
                    style = homeText(17, FontWeight.SemiBold),
                    color = spot.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Box {
                    WatchPill(home, container = spot.card, content = spot.text)
                    home.watchMenu()
                }
                Text(
                    home.syncLine,
                    style = homeText(11, FontWeight.Medium),
                    color = if (home.syncStale) spot.warn else spot.muted,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp, end = 6.dp)
                )
            }
        }
    }
    item(key = "spot-days") {
        Row(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 18.dp)
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (5 downTo 0).forEach { back ->
                val day = home.today.minusDays(back.toLong())
                val selected = day == home.date
                val hasData = day in home.daysWithData
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 58.dp)
                        .clip(morphShape(selected, selectedPercent = 28f, restPercent = 50f))
                        .background(if (selected) spot.selected else spot.chip)
                        .selectable(selected = selected, role = Role.Tab, onClick = { home.onSelectDate(day) })
                        .semantics { contentDescription = FULL_DATE.format(day) + if (hasData) ", has data" else ", no data" }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                        style = homeText(11, FontWeight.SemiBold),
                        color = if (selected) spot.onSelected else spot.muted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${day.dayOfMonth}",
                        style = homeText(18, FontWeight.Bold),
                        color = if (selected) spot.onSelected else spot.text
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !hasData -> Color.Transparent
                                    selected -> spot.onSelected
                                    else -> spot.accentInk
                                }
                            )
                    )
                }
            }
        }
    }
}

private fun LazyListScope.spotlightCards(home: Home) {
    item(key = "spot-hero") {
        // Picking another day crossfades the hero on the expressive effects spring.
        Crossfade(
            targetState = home.date,
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "day",
            modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).riseIn(0).morphFrom("steps")
        ) { SpotlightHero(home) }
    }
    item(key = "spot-grid") {
        Row(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp)
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .riseIn(1),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SpotlightHeart(home, Modifier.weight(1f).fillMaxHeight().heightIn(min = 222.dp))
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SpotlightSleep(home, Modifier.weight(1f).fillMaxWidth())
                SpotlightActive(home, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
    if (home.isToday && (home.stepStreak > 0 || home.sleepStreak > 0)) {
        item(key = "spot-streaks") {
            Row(
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .riseIn(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StreakTile(home.stepStreak, "day", "Step goal", home.onSteps, Modifier.weight(1f))
                StreakTile(home.sleepStreak, "night", "${compactDuration(home.sleepGoalMin)} sleep", home.onSleep, Modifier.weight(1f))
            }
        }
    }
    item(key = "spot-workout") {
        val (title, sub) = workoutLines(home, emptyTitle = "No workout yet")
        Row(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(spot.card)
                .clickable(onClickLabel = "Open workouts", onClick = home.onWorkouts)
                .padding(14.dp)
                .riseIn(2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(spot.tile),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = spot.accentInk, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = homeText(15, FontWeight.SemiBold), color = spot.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = homeText(12, FontWeight.Medium), color = spot.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            StartPill(container = spot.text, content = spot.ground, onClick = home.onWorkouts)
        }
    }
}

/** "5 days" in a row at a goal, with the goal underneath. */
@Composable
private fun StreakTile(count: Int, unit: String, goal: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spot = LocalSpotlight.current
    // The flame swells for a moment when the streak grows while the screen is open; not from 0, which is also the value before loading.
    var seen by rememberSaveable { mutableIntStateOf(count) }
    val flame = remember { Animatable(1f) }
    LaunchedEffect(count) {
        if (seen > 0 && count > seen) {
            flame.animateTo(1.4f, spring(stiffness = Spring.StiffnessMedium))
            flame.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
        }
        seen = count
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(spot.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.LocalFireDepartment, contentDescription = null,
            tint = if (count > 0) spot.accentInk else spot.muted,
            modifier = Modifier.size(22.dp).graphicsLayer {
                scaleX = flame.value
                scaleY = flame.value
            }
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text("$count $unit${if (count == 1) "" else "s"}", style = homeText(16, FontWeight.Bold), color = spot.text, maxLines = 1)
            Text(goal, style = homeText(12, FontWeight.Medium), color = spot.muted, maxLines = 1)
        }
    }
}

@Composable
private fun SpotlightHero(home: Home, modifier: Modifier = Modifier) {
    val steps = home.stats.totalSteps
    val goal = home.stepGoal
    val (distance, unit) = home.distance
    val reached = steps >= goal
    val toGo = if (reached) "Goal reached" else "${formatCount(goal - steps)} to go"
    val haptics = LocalHapticFeedback.current
    val pop = remember { Animatable(1f) }
    if (home.celebrateGoal) {
        LaunchedEffect(Unit) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            pop.snapTo(0.6f)
            pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
            home.onGoalCelebrated()
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(spot.accent)
            .clickable(onClickLabel = "Open steps", onClick = home.onSteps)
            .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Steps", style = homeText(13, FontWeight.SemiBold), color = spot.onAccent, modifier = Modifier.weight(1f))
            Text(
                if (reached) "Goal reached" else "${percentOf(steps, goal)}% of goal",
                style = homeText(12, FontWeight.SemiBold),
                color = spot.accent,
                maxLines = 1,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    }
                    .clip(CircleShape).background(spot.onAccent).padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        FitText(
            text = formatCount(countUp(steps)),
            style = homeText(76, FontWeight.ExtraBold, tracking = -3f, lineHeight = 84),
            color = spot.onAccent,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            "$toGo · $distance $unit · ${formatCount(home.kcal)} kcal",
            style = homeText(13, FontWeight.Medium),
            color = spot.onAccentSoft
        )
        Spacer(Modifier.height(20.dp))
        // The capsules light up one after another on a spatial spring rather than all at once.
        val filled by animateFloatAsState(
            filledSegments(steps, goal, METER_CAPSULES).toFloat(),
            MaterialTheme.motionScheme.slowSpatialSpec(),
            label = "meter"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics(mergeDescendants = true) { contentDescription = "${formatCount(steps)} of ${formatCount(goal)} steps" },
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            repeat(METER_CAPSULES) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (i < filled.roundToInt()) spot.onAccent else spot.accentDim)
                )
            }
        }
    }
}

@Composable
private fun SpotCard(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(spot.card)
            .clickable(onClickLabel = "Open $label", onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        content = content
    )
}

@Composable
private fun SpotlightHeart(home: Home, modifier: Modifier = Modifier) {
    SpotCard("heart rate", home.onHeart, modifier.morphFrom("heart")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Heart rate", style = homeText(13, FontWeight.Medium), color = spot.muted, modifier = Modifier.weight(1f))
            if (home.live) LiveDot(spot.heart, home.bpm)
        }
        Spacer(Modifier.height(14.dp))
        ValueWithUnit(home.bpm?.let { "${countUp(it)}" } ?: "--", "bpm", 44, -1.5f, spot.text, spot.muted, unitSize = 14)
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        HeartBars(recentBpm(home.heart), Modifier.fillMaxWidth().height(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(restMax(home), style = homeText(11, FontWeight.Medium), color = spot.muted, maxLines = 1)
    }
}

@Composable
private fun SpotlightSleep(home: Home, modifier: Modifier = Modifier) {
    val night = home.night
    SpotCard("sleep", home.onSleep, modifier.morphFrom("sleep")) {
        Text("Sleep", style = homeText(13, FontWeight.Medium), color = spot.muted)
        Spacer(Modifier.height(6.dp))
        FitText(
            night?.let { compactDuration(it.asleepMin) } ?: "--",
            style = homeText(28, FontWeight.Bold, tracking = -0.8f),
            color = spot.text
        )
        Spacer(Modifier.weight(1f).heightIn(min = 6.dp))
        SleepStageBar(night, Modifier.fillMaxWidth().height(8.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            night?.let { "${formatTime(it.startMs, clockFormat())} to ${formatTime(it.endMs, clockFormat())}" } ?: "No sleep recorded",
            style = homeText(11, FontWeight.Medium),
            color = spot.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpotlightActive(home: Home, modifier: Modifier = Modifier) {
    SpotCard("activity", home.onSteps, modifier) {
        Text("Active", style = homeText(13, FontWeight.Medium), color = spot.muted)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ValueWithUnit("${countUp(home.activeMinutes)}", "min", 28, -0.8f, spot.text, spot.muted, modifier = Modifier.weight(1f))
            ProgressRing(
                progress = goalProgress(home.activeMinutes, ACTIVE_MINUTES_GOAL),
                color = spot.active,
                track = spot.activeTrack,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 4.dp))
        Text("of $ACTIVE_MINUTES_GOAL min", style = homeText(11, FontWeight.Medium), color = spot.muted, maxLines = 1)
    }
}

/** Recent heart readings as thin bars, the newest at full strength. */
@Composable
private fun HeartBars(bpm: List<Int>, modifier: Modifier = Modifier) {
    val description = if (bpm.isEmpty()) "No heart rate readings" else "Last ${bpm.size} heart rate readings, ${bpm.min()} to ${bpm.max()} bpm, latest ${bpm.last()}"
    val p = spot
    Canvas(modifier.semantics { contentDescription = description }) {
        val slots = HEART_BARS
        val barW = 3.4.dp.toPx()
        val gap = if (slots > 1) (size.width - barW * slots) / (slots - 1) else 0f
        val radius = CornerRadius(barW / 2, barW / 2)
        if (bpm.isEmpty()) {
            repeat(slots) { i ->
                val h = 4.dp.toPx()
                drawRoundRect(p.tile, Offset(i * (barW + gap), size.height - h), Size(barW, h), radius)
            }
            return@Canvas
        }
        val lo = bpm.min() - 10
        val hi = maxOf(bpm.max(), lo + 20)
        val minH = 6.dp.toPx()
        val offset = slots - bpm.size
        bpm.forEachIndexed { i, v ->
            val h = minH + (size.height - minH) * (v - lo) / (hi - lo).toFloat()
            val x = (offset + i) * (barW + gap)
            drawRoundRect(
                p.heart.copy(alpha = if (i == bpm.lastIndex) 1f else 0.45f),
                Offset(x, size.height - h), Size(barW, h), radius
            )
        }
    }
}

/** The night's stages left to right, each as long as it lasted. */
@Composable
private fun SleepStageBar(night: SleepNight?, modifier: Modifier = Modifier) {
    val runs = remember(night) { night?.let { stageRuns(it) } ?: emptyList() }
    if (runs.isEmpty()) {
        Box(modifier.clip(CircleShape).background(spot.tile))
        return
    }
    Row(modifier.semantics { contentDescription = "Sleep stages" }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        runs.forEach { (stage, minutes) ->
            Box(
                Modifier
                    .weight(minutes.coerceAtLeast(1).toFloat())
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        when (stage) {
                            SleepStage.AWAKE -> spot.awake
                            SleepStage.LIGHT -> spot.light
                            SleepStage.DEEP -> spot.deep
                            SleepStage.REM -> spot.rem
                        }
                    )
            )
        }
    }
}

/** Consecutive spans of the same stage joined, so the bar shows stretches rather than slivers. */
private fun stageRuns(night: SleepNight): List<Pair<SleepStage, Int>> {
    val runs = ArrayList<Pair<SleepStage, Int>>()
    night.spans.sortedBy { it.startMs }.forEach { s ->
        val minutes = ((s.endMs - s.startMs) / 60_000L).toInt()
        val last = runs.lastOrNull()
        if (last != null && last.first == s.stage) runs[runs.lastIndex] = last.first to last.second + minutes else runs += s.stage to minutes
    }
    return runs
}

@Composable
private fun ProgressRing(progress: Float, color: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 6.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        if (progress > 0f) {
            drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

/** The watch at the top right: a status dot and the battery, or what to do when it isn't linked. */
@Composable
private fun WatchPill(home: Home, container: Color, content: Color) {
    val battery = home.batteryLevel
    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClick = home.onWatchClick)
            .semantics(mergeDescendants = true) {
                contentDescription = if (battery != null) "${home.watchLabel}, battery $battery%" else home.watchLabel
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(home.statusColor))
        Spacer(Modifier.width(8.dp))
        Text(
            if (battery != null) "$battery%" else home.watchLabel,
            style = homeText(13, FontWeight.SemiBold),
            color = content,
            maxLines = 1
        )
        if (battery != null) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Watch, contentDescription = null, tint = content, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun StartPill(container: Color, content: Color, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .squish(press)
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Start a workout", onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("Start", style = homeText(13, FontWeight.Bold), color = content, maxLines = 1)
    }
}

@Composable
private fun LiveDot(color: Color, bpm: Int?) {
    // One quick swell per beat, at the measured rate.
    val periodMs = if (bpm != null && bpm in 30..220) 60_000 / bpm else 0
    val beat = if (periodMs == 0) {
        1f
    } else {
        val scale by rememberInfiniteTransition(label = "beat").animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                keyframes {
                    durationMillis = periodMs
                    1.45f at periodMs * 15 / 100 using FastOutSlowInEasing
                    1f at periodMs / 2 using LinearOutSlowInEasing
                }
            ),
            label = "beatScale"
        )
        scale
    }
    Box(
        Modifier
            .size(10.dp)
            .graphicsLayer {
                scaleX = beat
                scaleY = beat
            }
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = "Live" }
    )
}

/** A big number with its unit set small on the same baseline; the number shrinks to fit. */
@Composable
private fun ValueWithUnit(
    value: String,
    unit: String,
    size: Int,
    tracking: Float,
    color: Color,
    unitColor: Color,
    modifier: Modifier = Modifier,
    unitSize: Int = 13
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        FitText(
            value,
            style = homeText(size, FontWeight.Bold, tracking = tracking),
            color = color,
            modifier = Modifier.weight(1f, fill = false).alignByBaseline()
        )
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(unit, style = homeText(unitSize, FontWeight.Medium), color = unitColor, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
    }
}

private fun restMax(home: Home): String {
    fun bpm(v: Int) = if (v > 0) "$v" else "--"
    return "Rest ${bpm(home.restingHeartRate)} · Max ${bpm(home.stats.maxHeartRate)}"
}

/** The workout card's two lines: the day's newest workout, or a nudge (today) or the last one recorded. */
@Composable
private fun workoutLines(home: Home, emptyTitle: String): Pair<String, String> {
    val latest = home.workouts.maxByOrNull { it.startTime }
    if (latest != null) {
        val end = latest.endTime
        val length = if (end == null) "In progress" else durationText(((end - latest.startTime) / 60_000L).toInt().coerceAtLeast(0))
        val more = if (home.workouts.size > 1) " · +${home.workouts.size - 1} more" else ""
        return latest.sportName to "${formatTime(latest.startTime, clockFormat())} · $length$more"
    }
    if (!home.isToday) return "No workout" to "Nothing recorded this day"
    val insight = todayInsight(home.stats.totalSteps, home.stepGoal, home.activeMinutes, ACTIVE_MINUTES_GOAL, home.hour)
    return emptyTitle to insight
}

/** "Next alarm Tue 07:30", or nothing when no enabled alarm has a day chosen. */
@Composable
internal fun NextAlarmText(alarms: List<AlarmSlot>, modifier: Modifier = Modifier, nowProvider: () -> Long = System::currentTimeMillis) {
    val nowMs by produceState(nowProvider()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = nowProvider()
        }
    }
    val next = nextAlarm(alarms, Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDateTime()) ?: return
    Text(
        text = "Next alarm ${nextAlarmText(next, clockFormat())}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@OptIn(ExperimentalTextApi::class)
private fun onestAt(weight: FontWeight) = Font(
    R.font.onest, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

/** Onest up to ExtraBold, for the heavy home numerals. */
private val HomeFont = FontFamily(
    onestAt(FontWeight.Medium), onestAt(FontWeight.SemiBold), onestAt(FontWeight.Bold), onestAt(FontWeight.ExtraBold)
)

private fun homeText(size: Int, weight: FontWeight, tracking: Float = 0f, lineHeight: Int = (size * 1.3f).toInt()) = TextStyle(
    fontFamily = HomeFont,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
    fontFeatureSettings = "lnum, pnum"
)

private val EMPTY_STATS = TodayStats(0, 0f, 0, 0, 0, 0)

private const val METER_CAPSULES = 40
private const val HEART_BARS = 24
private const val LIVE_MS = 10 * 60_000L

private val LONG_DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val FULL_DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())

/** The resolved Spotlight palette, accent included. */
private val spot: SpotlightPalette
    @Composable @ReadOnlyComposable get() = LocalSpotlight.current

private fun percentOf(value: Int, goal: Int): Int = if (goal <= 0) 0 else (value * 100 / goal)

@Composable
private fun EmptyDashboard(
    isLinked: Boolean,
    isBusy: Boolean,
    hasSavedDevice: Boolean,
    onConnectClick: () -> Unit,
    onForgetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SolarCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            WatchIllustration()
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isLinked) "Waiting for your first sync" else "Connect your watch",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (!isBusy && !isLinked) {
                Spacer(Modifier.height(24.dp))
                val press = remember { MutableInteractionSource() }
                Button(
                    onClick = onConnectClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    interactionSource = press,
                    modifier = Modifier.squish(press).height(52.dp)
                ) {
                    Icon(
                        Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Connect watch", style = MaterialTheme.typography.labelLarge)
                }
                if (hasSavedDevice) {
                    TextButton(onClick = onForgetClick) {
                        Text("Forget watch", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
