package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.viewmodel.BatteryViewModel
import java.util.Locale

@Composable
fun BatteryScreen(
    onBack: (() -> Unit)? = null,
    viewModel: BatteryViewModel = hiltViewModel()
) {
    val batteryHistory by viewModel.batteryHistory.collectAsState()
    val currentBattery by viewModel.currentBattery.collectAsState()
    val drainRate by viewModel.drainRate.collectAsState()

    BatteryContent(
        batteryHistory = batteryHistory,
        currentBattery = currentBattery,
        drainRate = drainRate,
        onBack = onBack,
        onSyncClick = { viewModel.syncBattery() }
    )
}

@Composable
fun BatteryContent(
    batteryHistory: List<BatteryEntity>,
    currentBattery: Int?,
    drainRate: Float?,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if ((currentBattery ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Battery",
            subtitle = "HAYLOU SOLAR LS05",
            accent = BatteryColor,
            onBack = onBack,
            actions = { SyncButton(isSyncing = false, onClick = onSyncClick, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (currentBattery == null && batteryHistory.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.BatteryChargingFull,
                        color = BatteryColor,
                        title = "No battery data yet",
                        message = "Connect and sync your watch to see its charge level.",
                        actionLabel = "Sync now",
                        onAction = onSyncClick
                    )
                }
            } else {
                item {
                    HeadlineMetricCard(
                        icon = Icons.Rounded.BatteryChargingFull,
                        label = "Charge level",
                        value = currentBattery?.toString() ?: "--",
                        unit = "%",
                        color = tint,
                        secondary = buildList {
                            add("Drain" to (drainRate?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "--"))
                            val hoursLeft = if (currentBattery != null && drainRate != null && drainRate > 0f) {
                                currentBattery / drainRate
                            } else null
                            add("Time left" to (hoursLeft?.let { formatHours(it) } ?: "--"))
                        },
                        extra = {
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { ((currentBattery ?: 0) / 100f).coerceIn(0f, 1f) },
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
                val ordered = batteryHistory.sortedBy { it.timestamp }
                if (ordered.size >= 2) {
                    item {
                        ChartCard(title = "Level today") {
                            LineAreaChart(
                                data = ordered.map { it.percent.toFloat() },
                                color = BatteryColor,
                                minSpan = 10f,
                                xLabels = listOf(
                                    formatTime(ordered.first().timestamp, java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                                    formatTime(ordered.last().timestamp, java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                                )
                            )
                        }
                    }
                }
                if (ordered.isNotEmpty()) {
                    item {
                        ListCard(title = "Readings", items = ordered.reversed().take(50)) { battery ->
                            ValueRow(
                                primary = formatTime(battery.timestamp),
                                value = "${battery.percent}%",
                                valueColor = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatHours(hours: Float): String =
    if (hours >= 48f) "${(hours / 24f).toInt()} d" else "${hours.toInt()} h"
