package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.describe
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.caloriesKcal
import com.solarsync.app.domain.distanceText
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.goalPercent
import com.solarsync.app.domain.goalProgress
import com.solarsync.app.domain.nextAlarm
import com.solarsync.app.domain.nextAlarmText
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.*
import com.solarsync.app.viewmodel.DashboardViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

const val ACTIVE_MINUTES_GOAL = 30
const val HR_HOURS_GOAL = 12

@Composable
fun DashboardScreen(
    onNavigateToHeartRate: () -> Unit,
    onNavigateToSteps: () -> Unit,
    onNavigateToBattery: () -> Unit,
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
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val heartSeries by viewModel.heartSeries.collectAsStateWithLifecycle()
    val stepSpark by viewModel.stepSpark.collectAsStateWithLifecycle()
    val todaySummary by viewModel.todaySummary.collectAsStateWithLifecycle()
    val streak by viewModel.streak.collectAsStateWithLifecycle()
    val workouts by viewModel.todayWorkouts.collectAsStateWithLifecycle()
    val stepGoal by viewModel.stepGoal.collectAsStateWithLifecycle()
    val heightCm by viewModel.heightCm.collectAsStateWithLifecycle()
    val weightKg by viewModel.weightKg.collectAsStateWithLifecycle()
    val metric by viewModel.metric.collectAsStateWithLifecycle()
    val lastSyncMs by viewModel.lastSyncMs.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val lastNightAsleepMin by viewModel.lastNightAsleepMin.collectAsStateWithLifecycle()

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
        hrSpark = heartSeries.spark,
        hrHours = heartSeries.hours,
        hrCount = heartSeries.count,
        stepSpark = stepSpark,
        date = today,
        workouts = workouts,
        streakDays = streak,
        stepGoal = stepGoal,
        heightCm = heightCm,
        weightKg = weightKg,
        metric = metric,
        lastSyncMs = lastSyncMs,
        alarms = alarms,
        lastNightAsleepMin = lastNightAsleepMin,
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
        onNavigateToBattery = onNavigateToBattery,
        onNavigateToWorkouts = onNavigateToWorkouts,
        onNavigateToSleep = onNavigateToSleep,
        onNavigateToSettings = onNavigateToSettings,
        onNavigateToDebug = onNavigateToDebug,
        showHealthBanner = showHealthBanner,
        onFixHealth = onNavigateToHealth,
        onDismissHealthBanner = viewModel::dismissHealthBanner
    )
}

@Composable
fun DashboardContent(
    connectionState: ConnectionState,
    deviceLabel: String,
    hasSavedDevice: Boolean,
    batteryLevel: Int?,
    isSyncing: Boolean,
    /** Null while today's numbers are still loading. */
    stats: TodayStats?,
    activeMinutes: Int,
    hrSpark: List<Float>,
    hrHours: Int,
    hrCount: Int,
    stepSpark: List<Float>,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onForgetClick: () -> Unit,
    onSyncClick: () -> Unit,
    onNavigateToHeartRate: () -> Unit,
    onNavigateToSteps: () -> Unit,
    onNavigateToBattery: () -> Unit,
    onNavigateToWorkouts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDebug: () -> Unit,
    onNavigateToSleep: () -> Unit = {},
    modifier: Modifier = Modifier,
    hour: Int = LocalTime.now().hour,
    date: LocalDate = LocalDate.now(),
    stepGoal: Int = 8000,
    restingHeartRate: Int = 0,
    workouts: List<WorkoutEntity> = emptyList(),
    streakDays: Int = 0,
    heightCm: Int = 170,
    weightKg: Int = 70,
    metric: Boolean = true,
    lastSyncMs: Long = 0L,
    alarms: List<AlarmSlot> = emptyList(),
    lastNightAsleepMin: Int? = null,
    /** The clock behind "Last synced"; tests pass a fixed one. */
    nowProvider: () -> Long = System::currentTimeMillis,
    showHealthBanner: Boolean = false,
    onFixHealth: () -> Unit = {},
    onDismissHealthBanner: () -> Unit = {}
) {
    val isConnected = connectionState is ConnectionState.Connected
    val isUnknownProtocol = connectionState is ConnectionState.ConnectedUnknownProtocol
    val isLinked = isConnected || isUnknownProtocol
    val isBusy = connectionState is ConnectionState.Connecting || connectionState is ConnectionState.Reconnecting
    val isLoading = stats == null
    val shown = stats ?: EMPTY_STATS
    val hasData = !isLoading && (shown.totalSteps > 0 || shown.avgHeartRate > 0f || hrCount > 0 || stepSpark.isNotEmpty())

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val statusColor = when {
        isLinked -> BatteryColor
        isBusy -> SolarAmber
        else -> Color(0xFFB0B8C4)
    }
    val chipLabel = when {
        isLinked -> deviceLabel
        isBusy -> "Connecting..."
        else -> "Tap to connect"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            SolarHero(
                hour = hour,
                date = date,
                topActions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White.copy(alpha = 0.85f))
                    }
                },
                chip = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f, fill = false)) {
                            ConnectionChip(
                                statusColor = statusColor,
                                label = chipLabel,
                                batteryPercent = if (isLinked) batteryLevel else null,
                                onClick = { if (isLinked || isBusy) menuOpen = true else onConnectClick() }
                            )
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isLinked) "Disconnect" else "Cancel") },
                                    onClick = {
                                        menuOpen = false
                                        onDisconnectClick()
                                    }
                                )
                            }
                        }
                        if (streakDays > 0) {
                            Spacer(Modifier.width(8.dp))
                            StreakChip(streakDays)
                        }
                    }
                }
            ) {
                if (hasData) {
                    Spacer(Modifier.height(20.dp))
                    RingsSection(
                        steps = shown.totalSteps,
                        stepGoal = stepGoal,
                        activeMinutes = activeMinutes,
                        hrHours = hrHours
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        item {
            Column(
                modifier = Modifier.padding(horizontal = ScreenGutter),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                if (isConnected) {
                    SyncButton(
                        isSyncing = isSyncing,
                        onClick = onSyncClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (lastSyncMs > 0L) {
                        LastSyncedText(lastSyncMs, Modifier.fillMaxWidth(), nowProvider)
                    }
                }
                if (alarms.any { it.enabled }) {
                    NextAlarmText(alarms, Modifier.fillMaxWidth(), nowProvider)
                }
            }
        }

        if (hasData) {
            item {
                StatGrid(
                    stats = shown,
                    activeMinutes = activeMinutes,
                    restingHeartRate = restingHeartRate,
                    heightCm = heightCm,
                    weightKg = weightKg,
                    metric = metric,
                    batteryLevel = batteryLevel,
                    batteryCaption = if (isLinked) deviceLabel else "Last known",
                    hrSpark = hrSpark,
                    stepSpark = stepSpark,
                    stepGoal = stepGoal,
                    onHeartClick = onNavigateToHeartRate,
                    onStepsClick = onNavigateToSteps,
                    onBatteryClick = onNavigateToBattery,
                    modifier = Modifier.padding(horizontal = ScreenGutter).padding(top = 16.dp)
                )
            }
            item {
                WorkoutsToday(
                    workouts = workouts,
                    onClick = onNavigateToWorkouts,
                    modifier = Modifier.padding(horizontal = ScreenGutter, vertical = 16.dp)
                )
            }
            item {
                SolarCard(
                    modifier = Modifier.padding(horizontal = ScreenGutter).fillMaxWidth(),
                    onClick = onNavigateToSleep,
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconChip(Icons.Rounded.Bedtime, SleepColor)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sleep", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                lastNightAsleepMin?.let { "Last night: ${formatDuration(it)} asleep" }
                                    ?: "No sleep decoded yet. Tap to see captured frames.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (!isLoading) {
            item {
                EmptyDashboard(
                    isLinked = isLinked,
                    isBusy = isBusy,
                    hasSavedDevice = hasSavedDevice,
                    onConnectClick = onConnectClick,
                    onSyncClick = onSyncClick,
                    onForgetClick = onForgetClick,
                    modifier = Modifier.padding(horizontal = ScreenGutter, vertical = 16.dp)
                )
            }
        }
    }
}

/**
 * "Last synced 5 min ago". Owns its clock, so the 30 s tick recomposes only this Text and not the whole dashboard.
 * [nowProvider] is injectable so screenshot tests can use a fixed clock.
 */
@Composable
internal fun LastSyncedText(lastSyncMs: Long, modifier: Modifier = Modifier, nowProvider: () -> Long = System::currentTimeMillis) {
    val nowMs by produceState(nowProvider()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = nowProvider()
        }
    }
    Text(
        text = "Last synced ${relativeTimeText(nowMs, lastSyncMs)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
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

private val EMPTY_STATS = TodayStats(0, 0f, 0, 0, 0, 0)

@Composable
private fun RingsSection(steps: Int, stepGoal: Int, activeMinutes: Int, hrHours: Int) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ActivityRings(
            rings = listOf(
                RingSpec(goalProgress(steps, stepGoal), StepsColor),
                RingSpec(goalProgress(activeMinutes, ACTIVE_MINUTES_GOAL), ActiveColor),
                RingSpec(goalProgress(hrHours, HR_HOURS_GOAL), HeartColor)
            ),
            description = "Activity rings: ${formatCount(steps)} of ${formatCount(stepGoal)} steps, " +
                "$activeMinutes of $ACTIVE_MINUTES_GOAL active minutes, $hrHours of $HR_HOURS_GOAL heart rate hours",
            modifier = Modifier.widthIn(max = 272.dp).fillMaxWidth(0.8f)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(0.62f)) {
                FitText(
                    text = formatCount(steps),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp),
                    color = Color.White
                )
                Text(
                    text = "of ${formatCount(stepGoal)} steps",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RingLegend("Steps", formatCount(steps), StepsColor)
            RingLegend("Active", "$activeMinutes / $ACTIVE_MINUTES_GOAL min", ActiveColor)
            RingLegend("HR hours", "$hrHours / $HR_HOURS_GOAL h", HeartColor)
        }
    }
}

@Composable
private fun RingLegend(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape).background(color)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White
        )
    }
}

@Composable
private fun StatGrid(
    stats: TodayStats,
    activeMinutes: Int,
    restingHeartRate: Int,
    heightCm: Int,
    weightKg: Int,
    metric: Boolean,
    batteryLevel: Int?,
    batteryCaption: String,
    hrSpark: List<Float>,
    stepSpark: List<Float>,
    stepGoal: Int,
    onHeartClick: () -> Unit,
    onStepsClick: () -> Unit,
    onBatteryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val batteryTint = if ((batteryLevel ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatTile(
                icon = Icons.Rounded.Favorite,
                label = "Heart rate",
                value = if (stats.avgHeartRate > 0f) "${stats.avgHeartRate.toInt()}" else "--",
                unit = "bpm avg",
                color = HeartColor,
                subtitle = if (restingHeartRate > 0) "Resting $restingHeartRate bpm" else "Resting --",
                secondSubtitle = "Max ${stats.maxHeartRate} · Min ${stats.minHeartRate}",
                sparkline = hrSpark,
                onClick = onHeartClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StatTile(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                label = "Steps",
                value = formatCount(stats.totalSteps),
                unit = "steps",
                color = StepsColor,
                subtitle = "${goalPercent(stats.totalSteps, stepGoal)}% of goal",
                sparkline = stepSpark,
                onClick = onStepsClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatTile(
                icon = Icons.Rounded.Bolt,
                label = "Active time",
                value = "$activeMinutes",
                unit = "min",
                color = ActiveColor,
                subtitle = "Goal $ACTIVE_MINUTES_GOAL min",
                onClick = onStepsClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StatTile(
                icon = Icons.Rounded.BatteryChargingFull,
                label = "Battery",
                value = batteryLevel?.toString() ?: "--",
                unit = "%",
                color = batteryTint,
                subtitle = batteryCaption,
                onClick = onBatteryClick,
                glyph = { BatteryGlyph(percent = batteryLevel, color = batteryTint) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        val (distance, distanceUnit) = distanceText(stats.totalSteps, heightCm, metric)
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatTile(
                icon = Icons.Rounded.Route,
                label = "Distance",
                value = distance,
                unit = distanceUnit,
                color = StepsColor,
                subtitle = "Estimate from steps",
                onClick = onStepsClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StatTile(
                icon = Icons.Rounded.LocalFireDepartment,
                label = "Calories",
                value = formatCount(caloriesKcal(stats.totalSteps, weightKg)),
                unit = "kcal",
                color = HeartColor,
                subtitle = "Estimate from steps",
                onClick = onStepsClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun StreakChip(days: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.28f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = SolarAmber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = "$days-day streak",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WorkoutsToday(
    workouts: List<WorkoutEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SolarCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(20.dp)) {
        if (workouts.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconChip(Icons.Rounded.FitnessCenter, ActiveColor)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Workouts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "None today. See all workouts from your watch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            SectionTitle("Workouts today", trailing = "See all")
            workouts.forEach { w ->
                Spacer(Modifier.height(12.dp))
                val end = w.endTime
                ValueRow(
                    primary = w.sportName,
                    secondary = "Started ${formatTime(w.startTime, clockFormat())}",
                    value = if (end == null) "In progress" else durationText(((end - w.startTime) / 60_000L).toInt().coerceAtLeast(0))
                )
            }
        }
    }
}

@Composable
private fun EmptyDashboard(
    isLinked: Boolean,
    isBusy: Boolean,
    hasSavedDevice: Boolean,
    onConnectClick: () -> Unit,
    onSyncClick: () -> Unit,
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
                    "Pull steps and heart rate from your Haylou Solar LS05."
                } else {
                    "Steps, heart rate and battery appear here as soon as your Haylou Solar LS05 is linked."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!isBusy) {
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = if (isLinked) onSyncClick else onConnectClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(
                        if (isLinked) Icons.Rounded.Sync else Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (isLinked) "Sync now" else "Connect watch", style = MaterialTheme.typography.labelLarge)
                }
                if (!isLinked && hasSavedDevice) {
                    TextButton(onClick = onForgetClick) {
                        Text("Forget watch", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

