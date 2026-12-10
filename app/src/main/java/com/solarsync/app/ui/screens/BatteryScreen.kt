package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockSecondsFormat
import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.domain.lineChartDescription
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
    val batteryHistory by viewModel.batteryHistory.collectAsStateWithLifecycle()
    val currentBattery by viewModel.currentBattery.collectAsStateWithLifecycle()
    val drainRate by viewModel.drainRate.collectAsStateWithLifecycle()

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
    var listOpen by rememberSaveable { mutableStateOf(false) }
    val tint = if ((currentBattery ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Battery",
            subtitle = "Haylou Solar LS05",
            onBack = onBack,
            actions = { SyncButton(isSyncing = false, onClick = onSyncClick, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (currentBattery == null && batteryHistory.isEmpty()) {
                item(key = "empty", contentType = "card") {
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
                item(key = "headline", contentType = "card") {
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
                val ordered = batteryHistory.filter { it.percent in 0..100 }.sortedBy { it.timestamp }
                if (ordered.size >= 2) {
                    item(key = "chart", contentType = "card") {
                        val levels = remember(ordered) { ordered.map { it.percent.toFloat() } }
                        ChartCard(title = "Level today") {
                            LineAreaChart(
                                data = levels,
                                description = lineChartDescription("Battery level today", levels, "percent"),
                                color = BatteryColor,
                                minSpan = 10f,
                                xLabels = listOf(
                                    formatTime(ordered.first().timestamp, clockFormat()),
                                    formatTime(ordered.last().timestamp, clockFormat())
                                )
                            )
                        }
                    }
                }
                listCardItems(
                    title = "Readings",
                    items = ordered.asReversed().take(50),
                    key = { it.timestamp },
                    rowContentType = "reading",
                    expanded = listOpen,
                    onToggle = { listOpen = !listOpen }
                ) { battery ->
                    ValueRow(
                        primary = formatTime(battery.timestamp, clockSecondsFormat()),
                        value = "${battery.percent}%",
                        valueColor = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatHours(hours: Float): String =
    if (hours >= 48f) "${(hours / 24f).toInt()} d" else "${hours.toInt()} h"

