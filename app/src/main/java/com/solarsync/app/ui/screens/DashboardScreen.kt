package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.describe
import com.solarsync.app.ui.components.*
import com.solarsync.app.viewmodel.DashboardViewModel

@OptIn(ExperimentalMaterial3Api::class)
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

    val savedDevice by viewModel.savedDevice.collectAsState()
    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    var showPicker by remember { mutableStateOf(false) }

    val isConnected = connectionState is HaylouConnectionManager.ConnectionState.Connected
    val isUnknownProtocol = connectionState is HaylouConnectionManager.ConnectionState.ConnectedUnknownProtocol
    val isLinked = isConnected || isUnknownProtocol
    val canCancel = connectionState is HaylouConnectionManager.ConnectionState.Connecting ||
        connectionState is HaylouConnectionManager.ConnectionState.Reconnecting

    val deviceLabel = savedDevice?.name ?: savedDevice?.address ?: "Haylou Solar LS05"
    val statusText: String? = when (val state = connectionState) {
        is HaylouConnectionManager.ConnectionState.Connected -> "Connected to $deviceLabel"
        is HaylouConnectionManager.ConnectionState.ConnectedUnknownProtocol -> "Connected to $deviceLabel (unknown protocol)"
        is HaylouConnectionManager.ConnectionState.Reconnecting -> state.describe()
        is HaylouConnectionManager.ConnectionState.Connecting -> "Connecting to $deviceLabel..."
        else -> null
    }

    if (showPicker) {
        DevicePickerSheet(
            devices = discoveredDevices,
            isScanning = connectionState is HaylouConnectionManager.ConnectionState.Scanning,
            errorMessage = (connectionState as? HaylouConnectionManager.ConnectionState.Error)?.message,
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SolarSync") },
                actions = {
                    IconButton(onClick = onNavigateToDebug) {
                        Icon(Icons.Default.BugReport, contentDescription = "Debug")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Connection banner
            item {
                ConnectionBanner(
                    isConnected = isLinked,
                    batteryPercent = batteryLevel,
                    onConnectClick = {
                        if (savedDevice != null) {
                            viewModel.connectSaved()
                        } else {
                            showPicker = true
                            viewModel.startScan()
                        }
                    },
                    onDisconnectClick = { viewModel.disconnect() },
                    statusText = statusText,
                    canCancel = canCancel,
                    onForgetClick = if (savedDevice != null) ({ viewModel.forgetDevice() }) else null
                )
            }

            // Unknown protocol banner
            item {
                if (isUnknownProtocol) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Connected, but this watch doesn't speak the known protocol. " +
                                    "Open Debug and export a log so the protocol can be added.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onNavigateToDebug) {
                                Text("Open Debug")
                            }
                        }
                    }
                }
            }

            // Sync button
            item {
                if (isConnected) {
                    SyncButton(
                        isSyncing = isSyncing,
                        onClick = { viewModel.syncAllData() }
                    )
                }
            }

            // Sensor cards
            item {
                SensorCard(
                    icon = Icons.Default.Favorite,
                    title = "Heart Rate",
                    value = "${todayStats.avgHeartRate.toInt()}",
                    unit = "BPM avg",
                    color = Color(0xFFE53935),
                    subtitle = "Max: ${todayStats.maxHeartRate} BPM"
                )
            }

            item {
                SensorCard(
                    icon = Icons.Default.DirectionsWalk,
                    title = "Steps Today",
                    value = "${todayStats.totalSteps}",
                    unit = "steps",
                    color = Color(0xFF43A047),
                    subtitle = "Run: ${todayStats.runSteps} / Walk: ${todayStats.walkSteps}"
                )
            }

            item {
                SensorCard(
                    icon = Icons.Default.BatteryFull,
                    title = "Battery",
                    value = "${batteryLevel ?: "--"}",
                    unit = "%",
                    color = Color(0xFFFB8C00),
                    subtitle = if (isConnected) "Haylou Solar LS05" else "Not connected"
                )
            }

            // Quick nav
            item {
                Text(
                    text = "Details",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
                )
            }

            item {
                NavigationCard(
                    icon = Icons.Default.MonitorHeart,
                    title = "Heart Rate",
                    subtitle = "Live & history",
                    color = Color(0xFFE53935),
                    onClick = onNavigateToHeartRate
                )
            }

            item {
                NavigationCard(
                    icon = Icons.Default.DirectionsRun,
                    title = "Steps",
                    subtitle = "Activity & breakdown",
                    color = Color(0xFF43A047),
                    onClick = onNavigateToSteps
                )
            }

            item {
                NavigationCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = "Battery",
                    subtitle = "Usage & drain",
                    color = Color(0xFFFB8C00),
                    onClick = onNavigateToBattery
                )
            }

            item {
                NavigationCard(
                    icon = Icons.Default.History,
                    title = "History",
                    subtitle = "Trends & analysis",
                    color = Color(0xFF1E88E5),
                    onClick = onNavigateToHistory
                )
            }
        }
    }
}

@Composable
fun NavigationCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
