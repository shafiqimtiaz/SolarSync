package com.solarsync.app.ui.screens

import com.solarsync.app.domain.BatteryDay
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
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val canSync by viewModel.canSync.collectAsStateWithLifecycle()
    val days by viewModel.days.collectAsStateWithLifecycle()

    BatteryContent(
        batteryHistory = batteryHistory,
        days = days,
        currentBattery = currentBattery,
        drainRate = drainRate,
        onBack = onBack,
        onSyncClick = { viewModel.syncBattery() },
        isSyncing = isSyncing,
        canSync = canSync
    )
}

@Composable
fun BatteryContent(
    batteryHistory: List<BatteryEntity>,
    currentBattery: Int?,
    drainRate: Float?,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSyncing: Boolean = false,
    canSync: Boolean = false,
    days: List<BatteryDay> = emptyList()
) {
    var listOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Battery",
            subtitle = "Haylou Solar LS05",
            onBack = onBack
        )
        SyncRefreshBox(isSyncing = isSyncing, enabled = canSync, onSync = onSyncClick, modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (currentBattery == null && batteryHistory.isEmpty()) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.BatteryChargingFull,
                        color = BatteryColor,
                        title = "No battery data yet",
                        message = "The charge level comes in automatically while the watch is connected."
                    )
                }
            } else {
                item(key = "headline", contentType = "card") {
                    HeadlineMetricCard(
                        label = "Charge level",
                        value = currentBattery?.toString() ?: "--",
                        unit = "%",
                        chip = if ((currentBattery ?: 100) < LOW_BATTERY) "Low battery" else null,
                        secondary = buildList {
                            add("Drain" to (drainRate?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "--"))
                            val hoursLeft = if (currentBattery != null && drainRate != null && drainRate > 0f) {
                                currentBattery / drainRate
                            } else null
                            add("Time left" to (hoursLeft?.let { formatHours(it) } ?: "--"))
                        },
                        extra = {
                            HeroMeter((currentBattery ?: 0) / 100f, "Battery ${currentBattery ?: 0}%")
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
                if (days.count { it.gained > 0 || it.used > 0 } >= 2) {
                    item(key = "days", contentType = "card") { BatteryDaysCard(days) }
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
}

private fun formatHours(hours: Float): String =
    if (hours >= 48f) "${(hours / 24f).toInt()} d" else "${hours.toInt()} h"


/** Below this the hero says the battery is low. */
private const val LOW_BATTERY = 20
