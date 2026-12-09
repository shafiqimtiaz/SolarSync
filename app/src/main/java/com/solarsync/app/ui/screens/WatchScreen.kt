package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.describe
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.viewmodel.WatchUiState
import com.solarsync.app.viewmodel.WatchViewModel
import java.util.Locale

@Composable
fun WatchScreen(
    onBack: () -> Unit,
    onOpenHealth: () -> Unit,
    viewModel: WatchViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WatchContent(
        state = state,
        onBack = onBack,
        onOpenHealth = onOpenHealth,
        onSync = viewModel::syncNow,
        onReadWatchFace = viewModel::readWatchFace,
        onConnect = viewModel::connect,
        onDisconnect = viewModel::disconnect,
        onForget = viewModel::forget
    )
}

@Composable
fun WatchContent(
    state: WatchUiState,
    onBack: () -> Unit,
    onOpenHealth: () -> Unit,
    onSync: () -> Unit,
    onReadWatchFace: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onForget: () -> Unit,
    modifier: Modifier = Modifier,
    nowProvider: () -> Long = System::currentTimeMillis
) {
    val connected = state.connection is ConnectionState.Connected || state.connection is ConnectionState.ConnectedUnknownProtocol
    val tint = if ((state.battery ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Watch",
            subtitle = state.device?.name ?: "HAYLOU SOLAR LS05",
            accent = BatteryColor,
            onBack = onBack,
            actions = { SyncButton(isSyncing = state.isSyncing, onClick = onSync, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "battery", contentType = "card") {
                HeadlineMetricCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = "Watch charge",
                    value = state.battery?.toString() ?: "--",
                    unit = "%",
                    color = tint,
                    secondary = listOf(
                        "Time left" to (state.timeLeft ?: "--"),
                        "Last reading" to (state.batteryAt?.let { relativeTimeText(nowProvider(), it) } ?: "--")
                    ),
                    extra = {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { ((state.battery ?: 0) / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = tint,
                            trackColor = tint.copy(alpha = 0.18f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }
                )
            }
            item(key = "estimate", contentType = "card") {
                SolarCard(modifier = Modifier.fillMaxWidth()) {
                    val drain = state.drainPerHour
                    Text(
                        if (drain != null) {
                            String.format(Locale.US, "Draining %.1f%% per hour, from the last 14 days of readings.", drain)
                        } else {
                            "The time-left estimate needs at least two battery readings that show a drop."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item(key = "connection", contentType = "card") {
                SettingsCard("Connection") {
                    InfoRow("Status", state.connection.describe())
                    SettingsDivider()
                    InfoRow("Saved watch", state.device?.name ?: state.device?.address ?: "None")
                    SettingsDivider()
                    ActionRow(
                        "Connection health", onClick = onOpenHealth,
                        subtitle = "Android settings that keep SolarSync running"
                    )
                    SettingsDivider()
                    if (connected) {
                        ActionRow("Disconnect", onClick = onDisconnect, showChevron = false)
                    } else {
                        ActionRow("Connect", onClick = onConnect, showChevron = false)
                    }
                }
            }
            item(key = "details", contentType = "card") {
                SettingsCard("Watch details") {
                    InfoRow("Firmware", state.firmware ?: "Not read yet")
                    SettingsDivider()
                    InfoRow(
                        "Last sync",
                        if (state.lastSyncMs > 0) relativeTimeText(nowProvider(), state.lastSyncMs) else "Never"
                    )
                }
            }
            item(key = "face", contentType = "card") {
                val face = state.watchFace
                SettingsCard(
                    "Watch face",
                    note = "Changing the face from SolarSync is not available yet. Use the Haylou app for now."
                ) {
                    if (face != null) {
                        InfoRow("Face ID", face.plateId.toString())
                        SettingsDivider()
                        InfoRow("Screen", "${face.width} × ${face.height} px")
                        SettingsDivider()
                        InfoRow("Face type", face.type.toString())
                        SettingsDivider()
                        InfoRow("Largest face file", formatBytes(face.maxSizeBytes))
                    } else {
                        InfoRow("Status", if (connected) "Waiting for the watch" else "Connect to read it")
                    }
                    if (connected) {
                        SettingsDivider()
                        ActionRow("Read again", onClick = onReadWatchFace, showChevron = false)
                    }
                }
            }
            if (state.device != null) {
                item(key = "forget", contentType = "card") {
                    SettingsCard("Remove") {
                        ActionRow(
                            "Forget watch", onClick = onForget,
                            subtitle = "Removes the saved watch and its Android registration. On Android 16 and later it also removes the Bluetooth pairing.",
                            titleColor = MaterialTheme.colorScheme.error,
                            showChevron = false
                        )
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bytes"
}
