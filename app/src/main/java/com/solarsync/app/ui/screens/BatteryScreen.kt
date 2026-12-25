package com.solarsync.app.ui.screens

import com.solarsync.app.domain.BatteryDay
import com.solarsync.app.ui.clockSecondsFormat
import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.solarsync.app.ui.theme.LocalSpotlight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
        ScreenHeader(title = "Battery", onBack = onBack)
        SyncRefreshBox(isSyncing = isSyncing, enabled = canSync, onSync = onSyncClick, modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (currentBattery == null && batteryHistory.isEmpty()) {
                item(key = "empty", contentType = "hero") { EmptyBattery() }
            } else {
                item(key = "headline", contentType = "hero") { ChargeHero(currentBattery, drainRate) }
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

/** The charge as a plain number over one thick battery, with drain and time left under it. */
@Composable
private fun ChargeHero(percent: Int?, drainRate: Float?) {
    val spot = LocalSpotlight.current
    val low = percent != null && percent < LOW_BATTERY
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        if (percent == null) {
            Text("Charge not read yet", style = SpotType.headline, color = spot.text)
        } else {
            Row(Modifier.semantics(mergeDescendants = true) {}) {
                FitText("$percent", style = SpotType.display, color = spot.text, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
                Spacer(Modifier.width(4.dp))
                Text("%", style = SpotType.big, color = spot.muted, modifier = Modifier.alignByBaseline())
            }
        }
        if (low) Text("Low battery", style = SpotType.strong, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        BatteryBar(percent, if (low) MaterialTheme.colorScheme.error else BatteryColor)
        val hoursLeft = if (percent != null && drainRate != null && drainRate > 0f) percent / drainRate else null
        if (drainRate != null) {
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                if (hoursLeft != null) Figure("Time left", formatHours(hoursLeft), Modifier.weight(1f))
                Figure("Drain", String.format(Locale.US, "%.1f %%/h", drainRate), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    val spot = LocalSpotlight.current
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = SpotType.foot, color = spot.muted)
        FitText(value, style = SpotType.value, color = spot.text)
    }
}

/** A large battery: an outlined cell with its terminal, filled to the charge. */
@Composable
private fun BatteryBar(percent: Int?, color: Color) {
    val outline = LocalSpotlight.current.muted
    Canvas(
        Modifier.fillMaxWidth().height(72.dp)
            .semantics { contentDescription = percent?.let { "Battery $it%" } ?: "Battery level unknown" }
    ) {
        val nub = 8.dp.toPx()
        val line = 2.dp.toPx()
        val pad = 7.dp.toPx()
        val body = size.width - nub - 3.dp.toPx()
        drawRoundRect(outline, Offset(line / 2, line / 2), Size(body - line, size.height - line), CornerRadius(22.dp.toPx()), style = Stroke(line))
        drawRoundRect(outline, Offset(size.width - nub, size.height * 0.32f), Size(nub, size.height * 0.36f), CornerRadius(4.dp.toPx()))
        val share = (percent ?: 0).coerceIn(0, 100) / 100f
        if (share > 0f) {
            val width = ((body - 2 * pad) * share).coerceAtLeast(12.dp.toPx())
            drawRoundRect(color, Offset(pad, pad), Size(width, size.height - 2 * pad), CornerRadius(16.dp.toPx()))
        }
    }
}

@Composable
private fun EmptyBattery() {
    val spot = LocalSpotlight.current
    Column(Modifier.fillMaxWidth().padding(top = 48.dp)) {
        BatteryBar(null, spot.muted)
        Spacer(Modifier.height(32.dp))
        Text("No battery data yet", style = SpotType.headline, color = spot.text, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        Text("Sync your watch to start.", style = SpotType.label, color = spot.muted)
    }
}

private fun formatHours(hours: Float): String =
    if (hours >= 48f) "${(hours / 24f).toInt()} d" else "${hours.toInt()} h"


/** Below this the hero says the battery is low. */
private const val LOW_BATTERY = 20
