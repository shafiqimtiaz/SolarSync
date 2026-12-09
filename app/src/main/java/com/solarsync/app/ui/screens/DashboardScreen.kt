package com.solarsync.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.describe
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.*
import com.solarsync.app.viewmodel.DashboardViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

const val DEFAULT_STEP_GOAL = 8000
const val ACTIVE_MINUTES_GOAL = 30
const val HR_HOURS_GOAL = 12

@Composable
fun DashboardScreen(
    onNavigateToHeartRate: () -> Unit,
    onNavigateToSteps: () -> Unit,
    onNavigateToBattery: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToDebug: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val batteryLevel by viewModel.batteryLevel.collectAsState()
    val todayStats by viewModel.todayStats.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val recentHeartRates by viewModel.recentHeartRates.collectAsState()
    val recentSteps by viewModel.recentSteps.collectAsState()

    val savedDevice by viewModel.savedDevice.collectAsState()
    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    var showPicker by remember { mutableStateOf(false) }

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
        activeMinutes = todayStats.totalSteps / 100,
        heartRates = recentHeartRates,
        steps = recentSteps,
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
        onNavigateToDebug = onNavigateToDebug
    )
}

@Composable
fun DashboardContent(
    connectionState: ConnectionState,
    deviceLabel: String,
    hasSavedDevice: Boolean,
    batteryLevel: Int?,
    isSyncing: Boolean,
    stats: TodayStats,
    activeMinutes: Int,
    heartRates: List<HeartRateEntity>,
    steps: List<StepEntity>,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onForgetClick: () -> Unit,
    onSyncClick: () -> Unit,
    onNavigateToHeartRate: () -> Unit,
    onNavigateToSteps: () -> Unit,
    onNavigateToBattery: () -> Unit,
    onNavigateToDebug: () -> Unit,
    modifier: Modifier = Modifier,
    hour: Int = LocalTime.now().hour,
    date: LocalDate = LocalDate.now(),
    stepGoal: Int = DEFAULT_STEP_GOAL
) {
    val isConnected = connectionState is ConnectionState.Connected
    val isUnknownProtocol = connectionState is ConnectionState.ConnectedUnknownProtocol
    val isLinked = isConnected || isUnknownProtocol
    val isBusy = connectionState is ConnectionState.Connecting || connectionState is ConnectionState.Reconnecting
    val hasData = stats.totalSteps > 0 || stats.avgHeartRate > 0f || heartRates.isNotEmpty() || steps.isNotEmpty()

    val hrHours = remember(heartRates) {
        val zone = ZoneId.systemDefault()
        heartRates.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).hour }.distinct().size
    }
    val hrSpark = remember(heartRates) { heartRates.sortedBy { it.timestamp }.map { it.bpm.toFloat() } }
    val stepSpark = remember(steps) {
        var running = 0f
        steps.sortedBy { it.timestamp }.map { running += it.steps; running }
    }

    var menuOpen by remember { mutableStateOf(false) }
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
                    IconButton(onClick = onNavigateToDebug) {
                        Icon(Icons.Rounded.BugReport, contentDescription = "Debug", tint = Color.White.copy(alpha = 0.85f))
                    }
                },
                chip = {
                    Box {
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
                }
            ) {
                if (hasData) {
                    Spacer(Modifier.height(20.dp))
                    RingsSection(
                        steps = stats.totalSteps,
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
                if (isConnected) {
                    SyncButton(
                        isSyncing = isSyncing,
                        onClick = onSyncClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (hasData) {
            item {
                StatGrid(
                    stats = stats,
                    activeMinutes = activeMinutes,
                    batteryLevel = batteryLevel,
                    batteryCaption = if (isLinked) deviceLabel else "Last known",
                    hrSpark = hrSpark,
                    stepSpark = stepSpark,
                    stepGoal = stepGoal,
                    onHeartClick = onNavigateToHeartRate,
                    onStepsClick = onNavigateToSteps,
                    onBatteryClick = onNavigateToBattery,
                    modifier = Modifier.padding(horizontal = ScreenGutter, vertical = 16.dp)
                )
            }
        } else {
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

@Composable
private fun RingsSection(steps: Int, stepGoal: Int, activeMinutes: Int, hrHours: Int) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ActivityRings(
            rings = listOf(
                RingSpec(steps / stepGoal.toFloat(), StepsColor),
                RingSpec(activeMinutes / ACTIVE_MINUTES_GOAL.toFloat(), ActiveColor),
                RingSpec(hrHours / HR_HOURS_GOAL.toFloat(), HeartColor)
            ),
            modifier = Modifier.width(272.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatCount(steps),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp),
                    color = Color.White
                )
                Text(
                    text = "of ${formatCount(stepGoal)} steps",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.75f)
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
                color = Color.White.copy(alpha = 0.78f)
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
                subtitle = "Max ${stats.maxHeartRate} · Min ${stats.minHeartRate}",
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
                subtitle = "${(stats.totalSteps * 100 / stepGoal).coerceAtLeast(0)}% of goal",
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

private fun formatCount(n: Int): String = String.format(Locale.US, "%,d", n)
