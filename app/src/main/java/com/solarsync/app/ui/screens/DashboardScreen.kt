package com.solarsync.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.layout.Layout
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
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.domain.StepHistogram
import com.solarsync.app.domain.barChartDescription
import com.solarsync.app.domain.caloriesKcal
import com.solarsync.app.domain.compactDuration
import com.solarsync.app.domain.compactGoal
import com.solarsync.app.domain.dailyStepBars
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
    val histogram by viewModel.stepHistogram.collectAsStateWithLifecycle()
    val todaySummary by viewModel.todaySummary.collectAsStateWithLifecycle()
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val workouts by viewModel.todayWorkouts.collectAsStateWithLifecycle()
    val lastWorkout by viewModel.lastWorkout.collectAsStateWithLifecycle()
    val stepGoal by viewModel.stepGoal.collectAsStateWithLifecycle()
    val heightCm by viewModel.heightCm.collectAsStateWithLifecycle()
    val weightKg by viewModel.weightKg.collectAsStateWithLifecycle()
    val metric by viewModel.metric.collectAsStateWithLifecycle()
    val lastSyncMs by viewModel.lastSyncMs.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val nights by viewModel.nights.collectAsStateWithLifecycle()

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
        histogram = histogram,
        night = nightEndingOn(nights, selectedDate),
        summaries = summaries,
        today = today,
        date = selectedDate,
        onSelectDate = viewModel::selectDate,
        workouts = workouts,
        lastWorkout = lastWorkout,
        stepGoal = stepGoal,
        heightCm = heightCm,
        weightKg = weightKg,
        metric = metric,
        lastSyncMs = lastSyncMs,
        alarms = alarms,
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

/** The ground Today paints: Spotlight's near-black or Daylight's warm paper. */
@Composable
fun homeGround(): Color = if (LocalDarkTheme.current) Spotlight.Ground else Daylight.Ground

/** Today's three step ranges in Daylight. */
enum class HomeRange(val label: String, val days: Int) { DAY("Day", 1), WEEK("Week", 7), MONTH("Month", 30) }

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
    val histogram: StepHistogram,
    val night: SleepNight?,
    val summaries: List<DailySummaryEntity>,
    val workouts: List<WorkoutEntity>,
    val lastWorkout: WorkoutEntity?,
    val stepGoal: Int,
    val distance: Pair<String, String>,
    val kcal: Int,
    val syncLine: String,
    val onWatchClick: () -> Unit,
    val watchMenu: @Composable () -> Unit,
    val onSelectDate: (LocalDate) -> Unit,
    val onHeart: () -> Unit,
    val onSteps: () -> Unit,
    val onWorkouts: () -> Unit,
    val onSleep: () -> Unit,
    val onSettings: () -> Unit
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
    stepGoal: Int = 8000,
    restingHeartRate: Int = 0,
    heart: List<HeartRateEntity> = emptyList(),
    histogram: StepHistogram = StepHistogram.Empty,
    night: SleepNight? = null,
    summaries: List<DailySummaryEntity> = emptyList(),
    workouts: List<WorkoutEntity> = emptyList(),
    lastWorkout: WorkoutEntity? = null,
    heightCm: Int = 170,
    weightKg: Int = 70,
    metric: Boolean = true,
    lastSyncMs: Long = 0L,
    alarms: List<AlarmSlot> = emptyList(),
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
    val anyData = shown.totalSteps > 0 || heart.isNotEmpty() || histogram.peak != null || night != null || workouts.isNotEmpty()
    // A picked day with nothing on it still shows its (empty) cards; only an empty today asks to connect.
    val showCards = !isLoading && (anyData || date != today)
    val dark = LocalDarkTheme.current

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
            isLinked -> Spotlight.Live
            isBusy -> SolarAmber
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
        histogram = histogram,
        night = night,
        summaries = summaries,
        workouts = workouts,
        lastWorkout = lastWorkout,
        stepGoal = stepGoal,
        distance = distanceText(shown.totalSteps, heightCm, metric),
        kcal = caloriesKcal(shown.totalSteps, weightKg),
        syncLine = when {
            isSyncing -> "syncing…"
            lastSyncMs > 0L -> "synced ${relativeTimeText(nowMs, lastSyncMs)}"
            isConnected -> "pull down to sync"
            else -> "not connected"
        },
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
        onHeart = onNavigateToHeartRate,
        onSteps = onNavigateToSteps,
        onWorkouts = onNavigateToWorkouts,
        onSleep = onNavigateToSleep,
        onSettings = onNavigateToSettings
    )
    var range by rememberSaveable { mutableStateOf(HomeRange.DAY) }

    SyncRefreshBox(isSyncing = isSyncing, enabled = isConnected, onSync = onSyncClick, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(homeGround()),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (dark) spotlightHeader(home) else daylightHeader(home, range) { range = it }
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
                    modifier = Modifier.padding(horizontal = if (dark) 18.dp else 20.dp)
                )
            }
            if (showCards) {
                if (dark) spotlightCards(home) else daylightCards(home, range)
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
                tone = SolarAmber,
                actionLabel = "Cancel",
                onAction = onDisconnectClick
            )
            is ConnectionState.ConnectedUnknownProtocol -> StatusBanner(
                text = "Connected, but this watch doesn't speak the known protocol. Open Debug and export a log so the protocol can be added.",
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
                text = "Android may close the connection in the background.",
                tone = SolarAmber,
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
// Spotlight (dark)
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
                    .background(Spotlight.Tile)
                    .clickable(role = Role.Button, onClickLabel = "Open settings", onClick = home.onSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Spotlight.Text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(greeting(home.hour), style = homeText(12, FontWeight.Medium), color = Spotlight.Muted, maxLines = 1)
                Text(
                    LONG_DATE.format(home.date),
                    style = homeText(17, FontWeight.SemiBold),
                    color = Spotlight.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Box {
                WatchPill(home, container = Spotlight.Card, content = Spotlight.Text)
                home.watchMenu()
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
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) Spotlight.Yellow else Spotlight.Chip)
                        .selectable(selected = selected, role = Role.Tab, onClick = { home.onSelectDate(day) })
                        .semantics { contentDescription = FULL_DATE.format(day) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                        style = homeText(11, FontWeight.SemiBold),
                        color = if (selected) Spotlight.Ground else Spotlight.Muted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${day.dayOfMonth}",
                        style = homeText(18, FontWeight.Bold),
                        color = if (selected) Spotlight.Ground else Spotlight.Text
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
    item(key = "spot-workout") {
        val (title, sub) = workoutLines(home, emptyTitle = "No workout yet")
        Row(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Spotlight.Card)
                .clickable(onClickLabel = "Open workouts", onClick = home.onWorkouts)
                .padding(14.dp)
                .riseIn(2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Spotlight.Tile),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = Spotlight.Yellow, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = homeText(15, FontWeight.SemiBold), color = Spotlight.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = homeText(12, FontWeight.Medium), color = Spotlight.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            StartPill(container = Spotlight.Text, content = Spotlight.Ground, onClick = home.onWorkouts)
        }
    }
}

@Composable
private fun SpotlightHero(home: Home, modifier: Modifier = Modifier) {
    val steps = home.stats.totalSteps
    val goal = home.stepGoal
    val (distance, unit) = home.distance
    val toGo = if (steps >= goal) "Goal reached" else "${formatCount(goal - steps)} to go"
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Spotlight.Yellow)
            .clickable(onClickLabel = "Open steps", onClick = home.onSteps)
            .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Steps", style = homeText(13, FontWeight.SemiBold), color = Spotlight.Ground, modifier = Modifier.weight(1f))
            Text(
                "${percentOf(steps, goal)}% of goal",
                style = homeText(12, FontWeight.SemiBold),
                color = Spotlight.Yellow,
                maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(Spotlight.Ground).padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        FitText(
            text = formatCount(countUp(steps)),
            style = homeText(76, FontWeight.ExtraBold, tracking = -3f, lineHeight = 84),
            color = Spotlight.Ground,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            "$toGo · $distance $unit · ${formatCount(home.kcal)} kcal",
            style = homeText(13, FontWeight.Medium),
            color = Spotlight.OnYellowSoft
        )
        Spacer(Modifier.height(20.dp))
        val filled = filledSegments(steps, goal, METER_CAPSULES)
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
                        .background(if (i < filled) Spotlight.Ground else Spotlight.YellowDim)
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
            .background(Spotlight.Card)
            .clickable(onClickLabel = "Open $label", onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        content = content
    )
}

@Composable
private fun SpotlightHeart(home: Home, modifier: Modifier = Modifier) {
    SpotCard("heart rate", home.onHeart, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Heart rate", style = homeText(13, FontWeight.Medium), color = Spotlight.Muted, modifier = Modifier.weight(1f))
            if (home.live) LiveDot(Spotlight.Heart)
        }
        Spacer(Modifier.height(14.dp))
        ValueWithUnit(home.bpm?.let { "${countUp(it)}" } ?: "--", "bpm", 44, -1.5f, Spotlight.Text, Spotlight.Muted, unitSize = 14)
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        HeartBars(recentBpm(home.heart), Modifier.fillMaxWidth().height(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(restMax(home), style = homeText(11, FontWeight.Medium), color = Spotlight.Muted, maxLines = 1)
    }
}

@Composable
private fun SpotlightSleep(home: Home, modifier: Modifier = Modifier) {
    val night = home.night
    SpotCard("sleep", home.onSleep, modifier) {
        Text("Sleep", style = homeText(13, FontWeight.Medium), color = Spotlight.Muted)
        Spacer(Modifier.height(6.dp))
        FitText(
            night?.let { compactDuration(it.asleepMin) } ?: "--",
            style = homeText(28, FontWeight.Bold, tracking = -0.8f),
            color = Spotlight.Text
        )
        Spacer(Modifier.weight(1f).heightIn(min = 6.dp))
        SleepStageBar(night, Modifier.fillMaxWidth().height(8.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            night?.let { "${formatTime(it.startMs, clockFormat())} to ${formatTime(it.endMs, clockFormat())}" } ?: "No sleep recorded",
            style = homeText(11, FontWeight.Medium),
            color = Spotlight.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpotlightActive(home: Home, modifier: Modifier = Modifier) {
    SpotCard("activity", home.onSteps, modifier) {
        Text("Active", style = homeText(13, FontWeight.Medium), color = Spotlight.Muted)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ValueWithUnit("${countUp(home.activeMinutes)}", "min", 28, -0.8f, Spotlight.Text, Spotlight.Muted, modifier = Modifier.weight(1f))
            ProgressRing(
                progress = goalProgress(home.activeMinutes, ACTIVE_MINUTES_GOAL),
                color = Spotlight.Active,
                track = Spotlight.ActiveTrack,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 4.dp))
        Text("of $ACTIVE_MINUTES_GOAL min", style = homeText(11, FontWeight.Medium), color = Spotlight.Muted, maxLines = 1)
    }
}

/** Recent heart readings as thin bars, the newest at full strength. */
@Composable
private fun HeartBars(bpm: List<Int>, modifier: Modifier = Modifier) {
    val description = if (bpm.isEmpty()) "No heart rate readings" else "Last ${bpm.size} heart rate readings, ${bpm.min()} to ${bpm.max()} bpm, latest ${bpm.last()}"
    Canvas(modifier.semantics { contentDescription = description }) {
        val slots = HEART_BARS
        val barW = 3.4.dp.toPx()
        val gap = if (slots > 1) (size.width - barW * slots) / (slots - 1) else 0f
        val radius = CornerRadius(barW / 2, barW / 2)
        if (bpm.isEmpty()) {
            repeat(slots) { i ->
                val h = 4.dp.toPx()
                drawRoundRect(Spotlight.Tile, Offset(i * (barW + gap), size.height - h), Size(barW, h), radius)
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
                Spotlight.Heart.copy(alpha = if (i == bpm.lastIndex) 1f else 0.45f),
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
        Box(modifier.clip(CircleShape).background(Spotlight.Tile))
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
                            SleepStage.AWAKE -> Spotlight.Awake
                            SleepStage.LIGHT -> Spotlight.Light
                            SleepStage.DEEP -> Spotlight.Deep
                            SleepStage.REM -> Spotlight.Rem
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
// Daylight (light)
// ---------------------------------------------------------------------------------------------

private fun LazyListScope.daylightHeader(home: Home, range: HomeRange, onRange: (HomeRange) -> Unit) {
    item(key = "day-header") {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (home.isToday) "Today" else DAY_NAME.format(home.date),
                    style = homeText(30, FontWeight.Bold, tracking = -1f),
                    color = Daylight.Ink,
                    maxLines = 1,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "${LONG_DATE.format(home.date)} · ${home.syncLine}",
                    style = homeText(13, FontWeight.Medium),
                    color = Daylight.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = home.onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Daylight.Ink)
            }
            Box {
                WatchPill(home, container = Daylight.Ink, content = Color.White)
                home.watchMenu()
            }
        }
    }
    item(key = "day-range") {
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp)
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clip(CircleShape)
                .background(Daylight.Track)
                .padding(4.dp)
                .selectableGroup()
        ) {
            HomeRange.entries.forEach { r ->
                val selected = r == range
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 32.dp)
                        .clip(CircleShape)
                        .background(if (selected) Daylight.Card else Color.Transparent)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onRange(r) }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(r.label, style = homeText(13, FontWeight.SemiBold), color = if (selected) Daylight.Ink else Daylight.Muted)
                }
            }
        }
    }
}

private fun LazyListScope.daylightCards(home: Home, range: HomeRange) {
    item(key = "day-hero") {
        // Switching Day / Week / Month swaps the hero on the expressive springs.
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = range,
            transitionSpec = {
                val down = targetState.ordinal > initialState.ordinal
                (fadeIn(motion.defaultEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { if (down) it / 6 else -it / 6 }) togetherWith
                    fadeOut(motion.fastEffectsSpec())
            },
            label = "range",
            modifier = Modifier.padding(horizontal = 20.dp).padding(top = 10.dp).riseIn(0)
        ) { shownRange -> DaylightHero(home, shownRange) }
    }
    item(key = "day-grid") {
        val (distance, unit) = home.distance
        Column(
            modifier = Modifier.padding(horizontal = 20.dp).padding(top = 14.dp).riseIn(1),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                DayCard("Heart rate", home.bpm?.let { "${countUp(it)}" } ?: "--", "bpm", home.onHeart, Modifier.weight(1f).fillMaxHeight(), dot = home.live) {
                    Text(restMax(home), style = homeText(11, FontWeight.Medium), color = Daylight.Muted, maxLines = 1)
                }
                DayCard("Sleep", home.night?.let { compactDuration(it.asleepMin) } ?: "--", "", home.onSleep, Modifier.weight(1f).fillMaxHeight()) {
                    BlockMeter(filledSegments(home.night?.asleepMin ?: 0, SLEEP_GOAL_MIN, 10), Daylight.Sleep, "Sleep, ${home.night?.asleepMin ?: 0} of $SLEEP_GOAL_MIN minutes")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                DayCard("Active", "${countUp(home.activeMinutes)}", "min", home.onSteps, Modifier.weight(1f).fillMaxHeight()) {
                    BlockMeter(filledSegments(home.activeMinutes, ACTIVE_MINUTES_GOAL, 10), Daylight.Orange, "Active, ${home.activeMinutes} of $ACTIVE_MINUTES_GOAL minutes")
                }
                DayCard("Distance", distance, unit, home.onSteps, Modifier.weight(1f).fillMaxHeight()) {
                    Text("${formatCount(home.kcal)} kcal burned", style = homeText(11, FontWeight.Medium), color = Daylight.Muted, maxLines = 1)
                }
            }
        }
    }
    item(key = "day-workout") {
        val (title, sub) = workoutLines(home, emptyTitle = if (home.isToday) "No workout today" else "No workout")
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Daylight.Card)
                .clickable(onClickLabel = "Open workouts", onClick = home.onWorkouts)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .riseIn(2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Daylight.Ground),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = Daylight.Orange, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = homeText(14, FontWeight.SemiBold), color = Daylight.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = homeText(12, FontWeight.Medium), color = Daylight.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            StartPill(container = Daylight.Ink, content = Color.White, onClick = home.onWorkouts)
        }
    }
}

@Composable
private fun DaylightHero(home: Home, range: HomeRange, modifier: Modifier = Modifier) {
    val is24h = LocalIs24Hour.current
    val bins: List<Int>
    val label: String
    val big: Int
    val peakText: (Int) -> String
    val axis: List<String>
    if (range == HomeRange.DAY) {
        val h = home.histogram
        bins = h.bins
        label = "Steps"
        big = home.stats.totalSteps
        peakText = { i -> "Peak ${slotTime(i * h.slotMinutes, is24h)} · ${formatCount(bins[i])}" }
        axis = listOf(slotTime(0, is24h), slotTime(12 * 60, is24h), slotTime(23 * 60, is24h))
    } else {
        bins = dailyStepBars(home.summaries, home.date, range.days, home.stats.totalSteps)
        label = "Steps · daily average"
        big = bins.sum() / bins.size
        val first = home.date.minusDays((range.days - 1).toLong())
        val fmt = if (range == HomeRange.WEEK) WEEKDAY else SHORT_DATE
        peakText = { i -> "Peak ${fmt.format(first.plusDays(i.toLong()))} · ${formatCount(bins[i])}" }
        axis = listOf(fmt.format(first), fmt.format(first.plusDays((range.days / 2).toLong())), fmt.format(home.date))
    }
    val peak = bins.indices.maxByOrNull { bins[it] }?.takeIf { bins[it] > 0 }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Daylight.Ink)
            .clickable(onClickLabel = "Open steps", onClick = home.onSteps)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)
    ) {
        Text(label, style = homeText(13, FontWeight.Medium), color = Daylight.HeroMuted)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            FitText(
                formatCount(countUp(big)),
                style = homeText(56, FontWeight.Bold, tracking = -2.4f, lineHeight = 62),
                color = Color.White,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline()
            )
            Spacer(Modifier.width(8.dp))
            Text("/ ${compactGoal(home.stepGoal)}", style = homeText(16, FontWeight.Medium), color = Daylight.HeroMuted, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        Spacer(Modifier.height(10.dp))
        PeakLabel(
            text = peak?.let(peakText),
            position = peak?.let { (it + 0.5f) / bins.size },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        StepBars(bins, peak, Modifier.fillMaxWidth().height(112.dp))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(axis[0], style = homeText(10, FontWeight.Medium), color = Daylight.Axis, modifier = Modifier.weight(1f))
            Text(axis[1], style = homeText(10, FontWeight.Medium), color = Daylight.Axis, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text(axis[2], style = homeText(10, FontWeight.Medium), color = Daylight.Axis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

/** A one-line label centred over [position] (0..1 of the width), kept inside the row. */
@Composable
private fun PeakLabel(text: String?, position: Float?, modifier: Modifier = Modifier) {
    Layout(
        content = {
            Text(text ?: " ", style = homeText(11, FontWeight.SemiBold), color = Daylight.Orange, maxLines = 1)
        },
        modifier = modifier
    ) { measurables, constraints ->
        val label = measurables.first().measure(constraints.copy(minWidth = 0))
        val width = constraints.maxWidth
        val center = ((position ?: 0f) * width).toInt()
        val x = (center - label.width / 2).coerceIn(0, (width - label.width).coerceAtLeast(0))
        layout(width, label.height) { label.place(x, 0) }
    }
}

@Composable
private fun StepBars(bins: List<Int>, peak: Int?, modifier: Modifier = Modifier) {
    val description = barChartDescription("Steps", bins.map { it.toFloat() }, "steps")
    Canvas(modifier.semantics { contentDescription = description }) {
        val n = bins.size
        val slot = size.width / n
        val barW = (slot * 0.64f).coerceAtMost(8.dp.toPx())
        val stub = 3.dp.toPx()
        val radius = CornerRadius(barW / 2.5f, barW / 2.5f)
        val max = (bins.maxOrNull() ?: 0).coerceAtLeast(1)
        bins.forEachIndexed { i, v ->
            val h = if (v <= 0) stub else (size.height * v / max).coerceAtLeast(stub)
            val color = when {
                v <= 0 -> Daylight.EmptyBar
                i == peak -> Daylight.Orange
                else -> Color.White.copy(alpha = 0.85f)
            }
            drawRoundRect(color, Offset(i * slot + (slot - barW) / 2, size.height - h), Size(barW, h), radius)
        }
    }
}

@Composable
private fun DayCard(
    label: String,
    value: String,
    unit: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dot: Boolean = false,
    footer: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Daylight.Card)
            .clickable(onClickLabel = "Open ${label.lowercase()}", onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = homeText(13, FontWeight.Medium), color = Daylight.Muted, modifier = Modifier.weight(1f))
            if (dot) LiveDot(Daylight.Heart)
        }
        Spacer(Modifier.height(8.dp))
        ValueWithUnit(value, unit, 36, -1.2f, Daylight.Ink, Daylight.Muted)
        Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
        footer()
    }
}

@Composable
private fun BlockMeter(filled: Int, color: Color, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth().height(16.dp).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(10) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (i < filled) color else Daylight.MeterOff)
            )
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
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClickLabel = "Start a workout", onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("Start", style = homeText(13, FontWeight.Bold), color = content, maxLines = 1)
    }
}

@Composable
private fun LiveDot(color: Color) {
    Box(
        Modifier
            .size(10.dp)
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
    val last = home.lastWorkout
    val insight = todayInsight(home.stats.totalSteps, home.stepGoal, home.activeMinutes, ACTIVE_MINUTES_GOAL, home.hour)
    val sub = if (!LocalDarkTheme.current && last != null && last.endTime != null) {
        val minutes = ((last.endTime - last.startTime) / 60_000L).toInt().coerceAtLeast(0)
        val day = Instant.ofEpochMilli(last.startTime).atZone(ZoneId.systemDefault()).toLocalDate()
        "Last: ${last.sportName}, ${WEEKDAY.format(day)} · ${durationText(minutes)}"
    } else {
        insight
    }
    return emptyTitle to sub
}

/** "1 PM" / "13:00" for a slot that starts [minuteOfDay] after midnight. */
private fun slotTime(minuteOfDay: Int, is24h: Boolean): String {
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    if (is24h) return String.format(Locale.US, "%02d:%02d", h, m)
    val h12 = if (h % 12 == 0) 12 else h % 12
    val suffix = if (h < 12) "AM" else "PM"
    return if (m == 0) "$h12 $suffix" else String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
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

private const val SLEEP_GOAL_MIN = 8 * 60
private const val METER_CAPSULES = 40
private const val HEART_BARS = 24
private const val LIVE_MS = 10 * 60_000L

private val LONG_DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val FULL_DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())
private val DAY_NAME = DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())
private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val SHORT_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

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
                text = if (isLinked) "Waiting for your first sync" else "Connect your watch to see today's activity",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isLinked) {
                    "Steps and heart rate come in automatically. Pull down to sync now."
                } else {
                    "Steps, heart rate and battery appear here as soon as your Haylou Solar LS05 is linked."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!isBusy && !isLinked) {
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onConnectClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    modifier = Modifier.height(52.dp)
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
