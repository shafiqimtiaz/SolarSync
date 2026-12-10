package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.solarsync.app.domain.goalProgress
import com.solarsync.app.domain.nextAlarm
import com.solarsync.app.domain.nextAlarmText
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.domain.TodayCard
import com.solarsync.app.domain.TodayLayout
import com.solarsync.app.domain.todayInsight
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
    val layout by viewModel.todayLayout.collectAsStateWithLifecycle()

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
        layout = layout,
        onLayoutChange = viewModel::setTodayLayout,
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
    hrHours: Int,
    hrCount: Int,
    stepSpark: List<Float>,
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
    layout: TodayLayout = TodayLayout.Default,
    onLayoutChange: (TodayLayout) -> Unit = {},
    /** The clock behind "Synced …"; tests pass a fixed one. */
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
    var editing by rememberSaveable { mutableStateOf(false) }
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

    SyncRefreshBox(isSyncing = isSyncing, enabled = isConnected, onSync = onSyncClick, modifier = modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            SolarHero(
                hour = hour,
                date = date,
                topActions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = LocalHeroInk.current)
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
                    if (isConnected) {
                        SyncStatusText(isSyncing, lastSyncMs, nowProvider, Modifier.padding(start = 4.dp, top = 2.dp))
                    }
                }
            ) {
                if (hasData) {
                    Spacer(Modifier.height(20.dp))
                    RingsSection(
                        steps = shown.totalSteps,
                        stepGoal = stepGoal,
                        activeMinutes = activeMinutes,
                        hrHours = hrHours,
                        heightCm = heightCm,
                        weightKg = weightKg,
                        metric = metric,
                        hour = hour,
                        onClick = onNavigateToSteps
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
                if (alarms.any { it.enabled }) {
                    NextAlarmText(alarms, Modifier.fillMaxWidth(), nowProvider)
                }
            }
        }

        if (hasData) {
            val cards = if (editing) layout.order else layout.visible
            cards.forEach { card ->
                item(key = card.name) {
                    Column(modifier = Modifier.padding(horizontal = ScreenGutter).padding(top = 12.dp)) {
                        if (editing) {
                            CardEditBar(
                                card = card,
                                hidden = card in layout.hidden,
                                canMoveUp = layout.order.first() != card,
                                canMoveDown = layout.order.last() != card,
                                onMove = { by -> onLayoutChange(layout.move(card, by)) },
                                onToggle = { onLayoutChange(layout.toggle(card)) }
                            )
                        }
                        val dim = if (editing && card in layout.hidden) Modifier.alpha(0.4f) else Modifier
                        Box(modifier = dim) {
                            when (card) {
                                TodayCard.HEART -> HeartCard(
                                    stats = shown,
                                    restingHeartRate = restingHeartRate,
                                    onClick = if (editing) null else onNavigateToHeartRate
                                )
                                TodayCard.WORKOUTS -> WorkoutsToday(
                                    workouts = workouts,
                                    onClick = if (editing) null else onNavigateToWorkouts
                                )
                                TodayCard.SLEEP -> SleepCard(
                                    lastNightAsleepMin = lastNightAsleepMin,
                                    onClick = if (editing) null else onNavigateToSleep
                                )
                            }
                        }
                    }
                }
            }
            item(key = "edit") {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { editing = !editing }) {
                        Icon(
                            if (editing) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (editing) "Done" else "Edit cards")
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
}

/** "Synced 5 min ago · pull to sync" under the watch chip; "Syncing…" while a sync runs. */
@Composable
private fun SyncStatusText(isSyncing: Boolean, lastSyncMs: Long, nowProvider: () -> Long, modifier: Modifier = Modifier) {
    val nowMs by produceState(nowProvider()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = nowProvider()
        }
    }
    Text(
        text = when {
            isSyncing -> "Syncing…"
            lastSyncMs > 0L -> "Synced ${relativeTimeText(nowMs, lastSyncMs)} · pull to sync"
            else -> "Pull down to sync"
        },
        style = MaterialTheme.typography.labelMedium,
        color = LocalHeroInk.current.copy(alpha = 0.75f),
        modifier = modifier
    )
}

@Composable
private fun CardEditBar(
    card: TodayCard,
    hidden: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggle: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            card.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(start = 4.dp)
        )
        IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move ${card.label} up")
        }
        IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move ${card.label} down")
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (hidden) "Show ${card.label}" else "Hide ${card.label}"
            )
        }
    }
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
private fun RingsSection(
    steps: Int,
    stepGoal: Int,
    activeMinutes: Int,
    hrHours: Int,
    heightCm: Int,
    weightKg: Int,
    metric: Boolean,
    hour: Int,
    onClick: () -> Unit
) {
    val (distance, distanceUnit) = distanceText(steps, heightCm, metric)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val rays = LocalHeroRays.current
        val spin by rememberInfiniteTransition(label = "sun").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 90_000, easing = LinearEasing)),
            label = "rays"
        )
        ActivityRings(
            rings = listOf(RingSpec(goalProgress(steps, stepGoal), StepsColor)),
            description = "${formatCount(steps)} of ${formatCount(stepGoal)} steps",
            modifier = Modifier
                .widthIn(max = 240.dp)
                .fillMaxWidth(0.7f)
                .drawBehind { drawSun(rays, spin) }
                .clip(CircleShape)
                .clickable(onClickLabel = "Open steps", onClick = onClick)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(0.7f)) {
                FitText(
                    text = formatCount(steps),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 44.sp),
                    color = Ink
                )
                Text(
                    text = "of ${formatCount(stepGoal)} steps",
                    style = MaterialTheme.typography.labelLarge,
                    color = InkSoft,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "$distance $distanceUnit · ${formatCount(caloriesKcal(steps, weightKg))} kcal",
            style = MaterialTheme.typography.titleMedium,
            color = LocalHeroInk.current
        )
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            GoalBar("Active", "$activeMinutes of $ACTIVE_MINUTES_GOAL min", goalProgress(activeMinutes, ACTIVE_MINUTES_GOAL), ActiveColor, Modifier.weight(1f))
            GoalBar("Worn", "$hrHours of $HR_HOURS_GOAL h", goalProgress(hrHours, HR_HOURS_GOAL), HeartColor, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = todayInsight(steps, stepGoal, activeMinutes, ACTIVE_MINUTES_GOAL, hour),
            style = MaterialTheme.typography.headlineSmall,
            color = LocalHeroInk.current,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun GoalBar(label: String, value: String, progress: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {

            Text(label, style = MaterialTheme.typography.labelMedium, color = LocalHeroInk.current, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelMedium, color = LocalHeroInk.current, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .border(PopBorder, Ink.copy(alpha = 0.15f), CircleShape),
            color = color,
            trackColor = CardPaper,
            gapSize = 0.dp,
            drawStopIndicator = {}
        )
    }
}

@Composable
private fun HeartCard(
    stats: TodayStats,
    restingHeartRate: Int,
    onClick: (() -> Unit)?
) {
    SolarCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(Icons.Rounded.Favorite, color = HeartColor)
            Spacer(Modifier.width(10.dp))
            Text(
                "Heart rate",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (stats.avgHeartRate > 0f) "${stats.avgHeartRate.toInt()}" else "--",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "bpm average",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf(
                "Resting" to restingHeartRate,
                "Max" to stats.maxHeartRate,
                "Min" to stats.minHeartRate
            ).forEach { (label, bpm) ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (bpm > 0) "$bpm" else "--",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepCard(lastNightAsleepMin: Int?, onClick: (() -> Unit)?) {
    SolarCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(Icons.Rounded.Bedtime, color = SleepColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Sleep", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    lastNightAsleepMin?.let { "Last night: ${formatDuration(it)} asleep" }
                        ?: "Sleep tracking isn't supported on this watch yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StreakChip(days: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = SolarAmber,
        border = androidx.compose.foundation.BorderStroke(PopBorder, Ink.copy(alpha = 0.12f)),
        modifier = modifier.popShadow(CircleShape, PopShadow, Ink.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = "$days-day streak",
                style = MaterialTheme.typography.labelLarge,
                color = Ink,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WorkoutsToday(
    workouts: List<WorkoutEntity>,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    SolarCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(20.dp)) {
        if (workouts.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconChip(Icons.Rounded.FitnessCenter, color = ActiveColor)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Workouts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "None today",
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

private const val SUN_RAYS = 12

/** Sunburst behind the steps ring, an inked ring band and a paper face for the numbers. */
private fun DrawScope.drawSun(rays: Color, spin: Float) {
    val r = size.minDimension / 2f
    val band = size.minDimension * 0.066f
    val line = PopBorder.toPx()
    val c = center
    rotate(spin, c) {
        val reach = r * 1.26f
        val wedge = 360f / (SUN_RAYS * 2)
        for (i in 0 until SUN_RAYS) {
            drawArc(
                rays, startAngle = i * wedge * 2f, sweepAngle = wedge, useCenter = true,
                topLeft = Offset(c.x - reach, c.y - reach), size = Size(reach * 2f, reach * 2f)
            )
        }
    }
    drawCircle(Paper, r, c)
    drawCircle(Ink.copy(alpha = 0.15f), r, c, style = Stroke(line))
    drawCircle(CardPaper, r - band, c)
    drawCircle(Ink.copy(alpha = 0.15f), r - band, c, style = Stroke(line))
}
