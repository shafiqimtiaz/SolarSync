package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.describe
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.ui.theme.SolarOrange
import com.solarsync.app.viewmodel.WatchUiState
import com.solarsync.app.viewmodel.WatchViewModel

/** The fifth tab: a summary of the watch and the entries that do not need a tab of their own. */
@Composable
fun MoreScreen(
    onOpenWatch: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenAlarms: () -> Unit,
    onOpenCamera: () -> Unit,
    viewModel: WatchViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MoreContent(
        state = state,
        onOpenWatch = onOpenWatch,
        onOpenInsights = onOpenInsights,
        onOpenWorkouts = onOpenWorkouts,
        onOpenBattery = onOpenBattery,
        onOpenSettings = onOpenSettings,
        onOpenHealth = onOpenHealth,
        onOpenDebug = onOpenDebug,
        onOpenAutomation = onOpenAutomation,
        onOpenAlarms = onOpenAlarms,
        onOpenCamera = onOpenCamera
    )
}

@Composable
fun MoreContent(
    state: WatchUiState,
    onOpenWatch: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenAutomation: () -> Unit = {},
    onOpenAlarms: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    modifier: Modifier = Modifier,
    nowProvider: () -> Long = System::currentTimeMillis
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "More", subtitle = "SOLARSYNC", accent = SolarOrange)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "watch", contentType = "card") {
                WatchSummaryCard(state, onOpenWatch, nowProvider)
            }
            item(key = "explore", contentType = "card") {
                SettingsCard("Explore") {
                    ActionRow(
                        "Insights", onClick = onOpenInsights,
                        subtitle = "Your last 7 days in numbers"
                    )
                    SettingsDivider()
                    ActionRow(
                        "Workouts", onClick = onOpenWorkouts,
                        subtitle = "Sport sessions from the watch and their heart rate"
                    )
                    SettingsDivider()
                    ActionRow(
                        "Battery", onClick = onOpenBattery,
                        subtitle = "Charge level and drain today"
                    )
                    SettingsDivider()
                    ActionRow(
                        "Alarms", onClick = onOpenAlarms,
                        subtitle = "Three alarms on the watch"
                    )
                    SettingsDivider()
                    ActionRow(
                        "Camera remote", onClick = onOpenCamera,
                        subtitle = "Take photos with the watch's camera button"
                    )
                    SettingsDivider()
                    ActionRow(
                        "Automation", onClick = onOpenAutomation,
                        subtitle = "Rules, webhook and macro pad"
                    )
                }
            }
            item(key = "app", contentType = "card") {
                SettingsCard("App") {
                    ActionRow("Settings", onClick = onOpenSettings, subtitle = "Profile, watch settings, notifications, data")
                    SettingsDivider()
                    ActionRow(
                        "Connection health", onClick = onOpenHealth,
                        subtitle = "Android settings that keep SolarSync running"
                    )
                    SettingsDivider()
                    ActionRow(
                        "Bluetooth log", onClick = onOpenDebug,
                        subtitle = "What the app and the watch send each other"
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchSummaryCard(state: WatchUiState, onClick: () -> Unit, nowProvider: () -> Long) {
    val tint = if ((state.battery ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    val connected = state.connection is ConnectionState.Connected || state.connection is ConnectionState.ConnectedUnknownProtocol
    SolarCard(onClick = onClick, accent = BatteryColor) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(Icons.Rounded.Watch, BatteryColor, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Watch", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    state.device?.name ?: state.device?.address ?: "No watch chosen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    state.connection.describe(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (connected) BatteryColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BatteryGlyph(state.battery, tint)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        state.battery?.let { "$it%" } ?: "--",
                        style = MaterialTheme.typography.headlineSmall,
                        color = tint
                    )
                }
                Text(
                    if (state.lastSyncMs > 0) relativeTimeText(nowProvider(), state.lastSyncMs) else "Not synced yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
