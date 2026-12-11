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
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = ScreenGutter)
                    .padding(top = 8.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Row(modifier = Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                        if (streakDays > 0) StreakChip(streakDays)
                    }
                    TopPill(modifier = Modifier.align(Alignment.Center)) {
                        Text("Today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Row(modifier = Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            WatchPill(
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
                        IconButton(onClick = onNavigateToSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                if (isConnected) {
                    SyncStatusText(
                        isSyncing, lastSyncMs, nowProvider,
                        Modifier.fillMaxWidth().padding(top = 2.dp)
                    )
                }
                if (hasData) {
                    Spacer(Modifier.height(20.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        MiniRing(
                            label = "Sleep",
                            value = lastNightAsleepMin?.let { "${countUp(percentOf(it, SLEEP_GOAL_MIN))}%" } ?: "--",
                            progress = goalProgress(lastNightAsleepMin ?: 0, SLEEP_GOAL_MIN),
                            color = SleepColor,
                            description = lastNightAsleepMin?.let { "Sleep, ${formatDuration(it)} last night" } ?: "Sleep, none recorded",
                            onClick = onNavigateToSleep
                        )
                        MiniRing(
                            label = "Steps",
                            value = "${countUp(percentOf(shown.totalSteps, stepGoal))}%",
                            progress = goalProgress(shown.totalSteps, stepGoal),
                            color = StepsColor,
                            description = "Steps, ${formatCount(shown.totalSteps)} of ${formatCount(stepGoal)}",
                            onClick = onNavigateToSteps
                        )
                        MiniRing(
                            label = "Active",
                            value = "${countUp(activeMinutes)}",
                            progress = goalProgress(activeMinutes, ACTIVE_MINUTES_GOAL),
                            color = ActiveColor,
                            description = "Active, $activeMinutes of $ACTIVE_MINUTES_GOAL minutes",
                            onClick = onNavigateToSteps
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    val (distance, distanceUnit) = distanceText(shown.totalSteps, heightCm, metric)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                            MetricTile(
                                value = formatCount(countUp(shown.totalSteps)),
                                sub = "of ${formatCount(stepGoal)}",
                                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                                label = "Steps",
                                color = StepsColor,
                                onClick = onNavigateToSteps,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            MetricTile(
                                value = "$distance $distanceUnit",
                                sub = "${formatCount(caloriesKcal(shown.totalSteps, weightKg))} kcal",
                                icon = Icons.Rounded.Route,
                                label = "Distance",
                                color = SolarOrange,
                                onClick = onNavigateToSteps,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                            MetricTile(
                                value = "$hrHours h",
                                sub = "of $HR_HOURS_GOAL h worn",
                                icon = Icons.Rounded.Watch,
                                label = "Worn",
                                color = HeartColor,
                                onClick = onNavigateToHeartRate,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            MetricTile(
                                value = batteryLevel?.let { "$it%" } ?: "--",
                                sub = if (isLinked) deviceLabel else "Not connected",
                                icon = Icons.Rounded.BatteryFull,
                                label = "Watch battery",
                                color = BatteryColor,
                                onClick = null,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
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
            item(key = "myday") {
                Column(modifier = Modifier.padding(horizontal = ScreenGutter).padding(top = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "My day",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).semantics { heading() }
                        )
                        FilledIconButton(
                            onClick = { editing = !editing },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (editing) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (editing) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                if (editing) Icons.Rounded.Check else Icons.Rounded.Edit,
                                contentDescription = if (editing) "Done" else "Edit cards",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    DashRow(
                        icon = Icons.Rounded.AutoAwesome,
                        color = SolarAmber,
                        title = "Your day so far",
                        sub = todayInsight(shown.totalSteps, stepGoal, activeMinutes, ACTIVE_MINUTES_GOAL, hour),
                        onClick = null
                    )
                }
            }
            val cards = if (editing) layout.order else layout.visible
            cards.forEachIndexed { index, card ->
                item(key = card.name) {
                    Column(modifier = Modifier.padding(horizontal = ScreenGutter).padding(top = 10.dp).riseIn(index)) {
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
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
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

private const val SLEEP_GOAL_MIN = 8 * 60

private fun percentOf(value: Int, goal: Int): Int = if (goal <= 0) 0 else (value * 100 / goal)

/** One of the three rings across the top: the number inside, the name and a chevron under it. */
@Composable
private fun MiniRing(
    label: String,
    value: String,
    progress: Float,
    color: Color,
    description: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Open $label", onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        ActivityRings(
            rings = listOf(RingSpec(progress, color)),
            description = description,
            modifier = Modifier.size(92.dp)
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** A compact grid tile: the value and a chevron on top, a grey line under it, the metric's icon and name at the foot. */
@Composable
private fun MetricTile(
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    SolarCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FitText(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.weight(1f))
            if (onClick != null) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            sub,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Spacer(Modifier.weight(1f).defaultMinSize(minHeight = 18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

/** A slim list row: a rounded icon well, a bold line and a grey line, and a chevron when it opens something. */
@Composable
private fun DashRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    title: String,
    sub: String,
    onClick: (() -> Unit)?
) {
    SolarCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A dark pill in the top bar. */
@Composable
private fun TopPill(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val base = modifier
        .heightIn(min = 36.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    Row(
        modifier = (if (onClick != null) base.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick) else base)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** The watch's state at the top right: a status dot and the battery, or what to do when it isn't linked. */
@Composable
private fun WatchPill(statusColor: Color, label: String, batteryPercent: Int?, onClick: () -> Unit) {
    TopPill(onClick = onClick, modifier = Modifier.semantics { contentDescription = if (batteryPercent != null) "$label, battery $batteryPercent%" else label }) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
        Spacer(Modifier.width(8.dp))
        Text(
            if (batteryPercent != null) "$batteryPercent%" else label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.Watch, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun HeartCard(
    stats: TodayStats,
    restingHeartRate: Int,
    onClick: (() -> Unit)?
) {
    fun bpm(v: Int) = if (v > 0) "$v" else "--"
    DashRow(
        icon = Icons.Rounded.Favorite,
        color = HeartColor,
        title = if (stats.avgHeartRate > 0f) "${stats.avgHeartRate.toInt()} bpm" else "-- bpm",
        sub = "Resting ${bpm(restingHeartRate)} · Max ${bpm(stats.maxHeartRate)} · Min ${bpm(stats.minHeartRate)}",
        onClick = onClick
    )
}

@Composable
private fun SleepCard(lastNightAsleepMin: Int?, onClick: (() -> Unit)?) {
    DashRow(
        icon = Icons.Rounded.Bedtime,
        color = SleepColor,
        title = lastNightAsleepMin?.let { formatDuration(it) } ?: "Sleep",
        sub = if (lastNightAsleepMin != null) "Asleep last night" else "No sleep recorded yet. Wear the watch overnight",
        onClick = onClick
    )
}

@Composable
private fun StreakChip(days: Int, modifier: Modifier = Modifier) {
    TopPill(modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "$days-day streak" }) {
        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = SolarAmber, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("$days", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** Today's workouts: a row per workout with its start time in a tinted pill, like a timeline. */
@Composable
private fun WorkoutsToday(
    workouts: List<WorkoutEntity>,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (workouts.isEmpty()) {
        DashRow(icon = Icons.Rounded.FitnessCenter, color = ActiveColor, title = "Workouts", sub = "None today", onClick = onClick)
        return
    }
    SolarCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today's activities", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        workouts.forEach { w ->
            Spacer(Modifier.height(10.dp))
            val end = w.endTime
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ActiveColor.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = ActiveColor, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(formatTime(w.startTime, clockFormat()), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.width(12.dp))
                Text(w.sportName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(
                    if (end == null) "In progress" else durationText(((end - w.startTime) / 60_000L).toInt().coerceAtLeast(0)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
