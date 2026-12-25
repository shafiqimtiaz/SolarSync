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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.solarsync.app.domain.stageBlocks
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
    val showWatch: Boolean,
    val watchLabel: String,
    val batteryLevel: Int?,
    val today: LocalDate,
    val date: LocalDate,
    val hour: Int,
    val stats: TodayStats,
    val activeMinutes: Int,
    val heart: List<HeartRateEntity>,
    val live: Boolean,
    val night: SleepNight?,
    val workouts: List<WorkoutEntity>,
    val stepGoal: Int,
    val distance: Pair<String, String>,
    val kcal: Int,
    /** Null when there is nothing to say, or the empty state already says it. */
    val syncLine: String?,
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
    // The empty state has its own Connect button; a pill and a sync time above it would contradict it.
    val asksToConnect = !isLoading && !showCards && !isLinked && !isBusy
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
            else -> spot.muted
        },
        showWatch = !asksToConnect,
        watchLabel = when {
            isLinked -> deviceLabel
            connectionState is ConnectionState.Reconnecting -> "Reconnecting"
            isBusy -> "Connecting"
            else -> "Tap to connect"
        },
        batteryLevel = if (isLinked) batteryLevel else null,
        today = today,
        date = date,
        hour = hour,
        stats = shown,
        activeMinutes = activeMinutes,
        heart = heart,
        live = isConnected && date == today && heart.lastOrNull()?.let { nowMs - it.timestamp < LIVE_MS } == true,
        night = night,
        workouts = workouts,
        stepGoal = stepGoal,
        distance = distanceText(shown.totalSteps, heightCm, metric),
        kcal = caloriesKcal(shown.totalSteps, weightKg),
        syncLine = when {
            asksToConnect -> null
            isSyncing -> "syncing…"
            lastSyncMs > 0L -> "synced ${relativeTimeText(nowMs, lastSyncMs)}"
            isConnected -> "pull down to sync"
            else -> null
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
                        modifier = Modifier.padding(horizontal = ScreenGutter)
                    )
                }
            }
            if (!isLoading) {
                item { NextAlarmRow(alarms, nowProvider, Modifier.padding(horizontal = 18.dp)) }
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
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(4.dp))
        when (connectionState) {
            is ConnectionState.Reconnecting, ConnectionState.Connecting -> StatusBanner(
                text = if (connectionState is ConnectionState.Reconnecting) connectionState.describe() else "Connecting to $deviceLabel",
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
                Text(greeting(home.hour), style = SpotType.foot, color = spot.muted, maxLines = 1)
                Text(
                    LONG_DATE.format(home.date),
                    style = SpotType.strong.copy(fontSize = 17.sp, lineHeight = 22.sp),
                    color = spot.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (home.showWatch) {
                    Box {
                        WatchPill(home)
                        home.watchMenu()
                    }
                }
                if (home.syncLine != null) {
                    Text(
                        home.syncLine,
                        style = SpotType.foot,
                        color = if (home.syncStale) spot.warn else spot.muted,
                        maxLines = 1,
                        modifier = Modifier.offset(y = (-4).dp).padding(end = 6.dp)
                    )
                }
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
                        .clip(if (selected) RoundedCornerShape(16.dp) else CircleShape)
                        .background(if (selected) spot.selected else spot.chip)
                        .selectable(selected = selected, role = Role.Tab, onClick = { home.onSelectDate(day) })
                        .semantics { contentDescription = FULL_DATE.format(day) + if (hasData) ", has data" else ", no data" }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                        style = SpotType.foot,
                        color = if (selected) spot.onSelected else spot.muted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${day.dayOfMonth}",
                        style = SpotType.strong.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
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
            modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).riseIn(0)
        ) { SpotlightHero(home) }
    }
    item(key = "spot-grid") {
        val modifier = Modifier.padding(horizontal = 18.dp).padding(top = 10.dp).fillMaxWidth().riseIn(1)
        if (bigText()) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SpotlightHeart(home, Modifier.fillMaxWidth())
                SpotlightSleep(home, Modifier.fillMaxWidth())
                SpotlightActive(home, Modifier.fillMaxWidth())
            }
        } else {
            Row(modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpotlightHeart(home, Modifier.weight(1f).fillMaxHeight())
                Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpotlightSleep(home, Modifier.weight(1f).fillMaxWidth())
                    SpotlightActive(home, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
    item(key = "spot-group") {
        // Streaks and the workout read as one connected group.
        Column(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp)
                .fillMaxWidth()
                .riseIn(2)
                .clip(RoundedCornerShape(SpotRadius)),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (home.isToday && (home.stepStreak > 0 || home.sleepStreak > 0)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    StreakTile(home.stepStreak, "day", "Step goal", home.onSteps, Modifier.weight(1f))
                    StreakTile(home.sleepStreak, "night", "${compactDuration(home.sleepGoalMin)} sleep", home.onSleep, Modifier.weight(1f))
                }
            }
            WorkoutRow(home)
        }
    }
}

/** The day's newest workout in one line, with the way to start one. */
@Composable
private fun WorkoutRow(home: Home) {
    val latest = home.workouts.maxByOrNull { it.startTime }
    val title = if (latest == null) {
        if (home.isToday) "No workout yet" else "No workout"
    } else {
        val end = latest.endTime
        val length = if (end == null) "In progress" else durationText(((end - latest.startTime) / 60_000L).toInt().coerceAtLeast(0))
        val more = if (home.workouts.size > 1) " · +${home.workouts.size - 1}" else ""
        "${latest.sportName} · ${length.replace(' ', '\u00a0')}$more"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GROUP_INNER))
            .background(spot.card)
            .clickable(onClickLabel = "Open workouts", onClick = home.onWorkouts)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WorkoutTile(latest?.sportKind)
        Spacer(Modifier.width(14.dp))
        Text(title, style = SpotType.strong.copy(fontSize = 15.sp), color = spot.text, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        StartPill(onClick = home.onWorkouts)
    }
}

/** "5 days" in a row at a goal, with the goal underneath. */
@Composable
private fun StreakTile(count: Int, unit: String, goal: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
            .clip(RoundedCornerShape(GROUP_INNER))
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
            Text("$count $unit${if (count == 1) "" else "s"}", style = SpotType.strong.copy(fontSize = 16.sp), color = spot.text)
            Text(goal, style = SpotType.foot, color = spot.muted)
        }
    }
}

@Composable
private fun SpotlightHero(home: Home, modifier: Modifier = Modifier) {
    val steps = home.stats.totalSteps
    val goal = home.stepGoal
    val (distance, unit) = home.distance
    val reached = steps >= goal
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
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.accent)
            .clickable(onClickLabel = "Open steps", onClick = home.onSteps)
            .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Steps", style = SpotType.strong, color = spot.onAccent, modifier = Modifier.weight(1f))
            Text(
                if (reached) "Goal reached" else "${percentOf(steps, goal)}%",
                style = SpotType.strong.copy(fontSize = 12.sp),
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
            style = SpotType.display.copy(fontSize = 112.sp, lineHeight = 120.sp, letterSpacing = (-5).sp),
            color = spot.onAccent,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (home.isToday && home.hour < 12 && steps < goal / 10) {
            Text("Try a 10 minute walk", style = SpotType.strong.copy(fontSize = 16.sp), color = spot.onAccentSoft)
        }
        HeroMeter(goalProgress(steps, goal), "${formatCount(steps)} of ${formatCount(goal)} steps")
        HeroFigures(
            listOf(
                if (reached) "Over goal" to "+${formatCount(steps - goal)}" else "To go" to formatCount(goal - steps),
                "Distance" to "$distance $unit",
                "Energy" to "${formatCount(home.kcal)} kcal"
            )
        )
    }
}

@Composable
private fun SpotlightHeart(home: Home, modifier: Modifier = Modifier) {
    val recent = recentBpm(home.heart)
    Box(modifier) {
        MetricTile(
            label = "Heart rate",
            icon = Icons.Rounded.Favorite,
            value = home.bpm?.let { "${countUp(it)}" } ?: "No data",
            unit = home.bpm?.let { "bpm" },
            container = spot.heartCard,
            tint = spot.heart,
            onClick = home.onHeart,
            modifier = Modifier.fillMaxSize()
        ) {
            ThinBars(
                // Stubs stand in for the readings not taken yet, so the newest stays at the right.
                values = List((HEART_BARS - recent.size).coerceAtLeast(0)) { 0f } + recent.map { it.toFloat() },
                color = spot.heart,
                description = if (recent.isEmpty()) "No heart rate readings" else "Last ${recent.size} heart rate readings, ${recent.min()} to ${recent.max()} bpm, latest ${recent.last()}",
                floor = if (recent.isEmpty()) 0f else recent.min() - 10f,
                modifier = Modifier.fillMaxWidth().height(112.dp)
            )
        }
        if (home.live) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(20.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(spot.heart)
                    .semantics { contentDescription = "Live" }
            )
        }
    }
}

@Composable
private fun SpotlightSleep(home: Home, modifier: Modifier = Modifier) {
    val night = home.night
    MetricTile(
        label = "Sleep",
        icon = Icons.Rounded.Bedtime,
        value = night?.let { compactDuration(it.asleepMin) } ?: "No data",
        container = spot.sleepCard,
        tint = spot.light,
        onClick = home.onSleep,
        modifier = modifier
    ) {
        SleepStageBar(night, Modifier.fillMaxWidth().height(8.dp))
        if (night != null) {
            Text(
                "${formatTime(night.startMs, clockFormat())} to ${formatTime(night.endMs, clockFormat())}",
                style = SpotType.foot,
                color = spot.muted,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** Active minutes, with the goal ring standing in for the tile's icon. */
@Composable
private fun SpotlightActive(home: Home, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.activeCard)
            .clickable(onClickLabel = "Open activity", onClick = home.onSteps)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Active", style = SpotType.label, color = spot.muted)
            SpotValue("${countUp(home.activeMinutes)}", modifier = Modifier.padding(top = 4.dp))
            Text("of $ACTIVE_MINUTES_GOAL min", style = SpotType.foot, color = spot.muted)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            ProgressRing(goalProgress(home.activeMinutes, ACTIVE_MINUTES_GOAL), spot.active, spot.activeTrack, Modifier.fillMaxSize())
            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = spot.active, modifier = Modifier.size(24.dp))
        }
    }
}

/** The night's stages left to right, each as long as it lasted. */
@Composable
private fun SleepStageBar(night: SleepNight?, modifier: Modifier = Modifier) {
    val runs = remember(night) { night?.let { n -> stageBlocks(n).map { it.stage to ((it.endMs - it.startMs) / 60_000L).toInt() } } ?: emptyList() }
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
                    .background(spot.sleepStage(stage))
            )
        }
    }
}

@Composable
private fun ProgressRing(progress: Float, color: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 7.dp.toPx()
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

/** The watch at the top right: a status dot and the battery, or the way to connect. The banner names a connect in progress. */
@Composable
private fun WatchPill(home: Home) {
    val battery = home.batteryLevel
    val text = when {
        battery != null -> "$battery%"
        home.isLinked -> home.watchLabel
        home.isBusy -> null
        else -> "Connect"
    }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(spot.card)
            .clickable(role = Role.Button, onClick = home.onWatchClick)
            .semantics(mergeDescendants = true) {
                contentDescription = if (battery != null) "${home.watchLabel}, battery $battery%" else home.watchLabel
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(home.statusColor))
        if (text != null) {
            Spacer(Modifier.width(8.dp))
            Text(text, style = SpotType.strong, color = spot.text, maxLines = 1)
        }
        if (battery != null || home.isBusy) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Watch, contentDescription = null, tint = spot.text, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun StartPill(onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .squish(press)
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(spot.selected)
            .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Start a workout", onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("Start", style = SpotType.strong, color = spot.onSelected, maxLines = 1)
    }
}

/** The next alarm as a quiet line on the gutter, or nothing when no enabled alarm has a day chosen. */
@Composable
private fun NextAlarmRow(alarms: List<AlarmSlot>, nowProvider: () -> Long, modifier: Modifier = Modifier) {
    val nowMs by produceState(nowProvider()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = nowProvider()
        }
    }
    val next = nextAlarm(alarms, Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDateTime()) ?: return
    val text = nextAlarmText(next, clockFormat())
    Row(
        modifier = modifier
            .padding(start = 14.dp, top = 14.dp)
            .clearAndSetSemantics { contentDescription = "Next alarm $text" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = spot.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = SpotType.label, color = spot.muted)
    }
}

/** Large system fonts stack the bento instead of squeezing it. */
@Composable
private fun bigText(): Boolean = LocalDensity.current.fontScale > 1.3f

private val EMPTY_STATS = TodayStats(0, 0f, 0, 0, 0, 0)

private val GROUP_INNER = 6.dp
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
    // Fills what is left of the screen under the header and day strip, and may grow past it with large text.
    val height = (LocalConfiguration.current.screenHeightDp - 300).dp
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = height).padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WatchIllustration(size = 272.dp)
        Spacer(Modifier.height(32.dp))
        Text(
            text = if (isLinked) "Waiting for first sync" else "Connect your watch",
            style = SpotType.headline,
            color = spot.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        if (!isBusy) {
            Text(
                text = if (isLinked) "Pull down to sync" else "Keep it close, Bluetooth on",
                style = SpotType.label.copy(fontSize = 16.sp),
                color = spot.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (!isBusy && !isLinked) {
            Spacer(Modifier.height(32.dp))
            val press = remember { MutableInteractionSource() }
            Button(
                onClick = onConnectClick,
                shape = CircleShape,
                interactionSource = press,
                modifier = Modifier.squish(press).fillMaxWidth().heightIn(min = 60.dp)
            ) {
                Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Connect", style = SpotType.strong.copy(fontSize = 17.sp))
            }
            if (hasSavedDevice) {
                TextButton(onClick = onForgetClick, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Forget watch", color = spot.muted)
                }
            }
        }
    }
}
