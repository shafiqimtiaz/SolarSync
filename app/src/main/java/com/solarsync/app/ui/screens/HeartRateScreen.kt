package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockSecondsFormat
import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.domain.*
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.WarnColor
import com.solarsync.app.viewmodel.HeartRateViewModel
import com.solarsync.app.viewmodel.HeartUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HeartRateScreen(
    onBack: (() -> Unit)? = null,
    viewModel: HeartRateViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val canSync by viewModel.canSync.collectAsStateWithLifecycle()

    HeartRateContent(
        state = state,
        onRangeChange = viewModel::setRange,
        onDayChange = viewModel::setDay,
        onBack = onBack,
        onSyncClick = { viewModel.syncHeartRate() },
        isSyncing = isSyncing,
        canSync = canSync
    )
}

private val DAY_TITLE = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH)
private val DAY_SUBTITLE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

internal fun formatTime(millis: Long, formatter: DateTimeFormatter): String =
    formatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private fun parseDay(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

/** Daily summaries for the [days] days ending at [end], as one entry per calendar day (null = no row). */
internal fun windowOf(summaries: List<DailySummaryEntity>, end: LocalDate, days: Int): List<Pair<LocalDate, DailySummaryEntity?>> {
    val byDate = summaries.mapNotNull { s -> parseDay(s.date)?.let { it to s } }.toMap()
    return (days - 1 downTo 0).map { end.minusDays(it.toLong()).let { d -> d to byDate[d] } }
}

@Composable
fun HeartRateContent(
    state: HeartUiState,
    onRangeChange: (StatsRange) -> Unit,
    onDayChange: (LocalDate) -> Unit,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    isSyncing: Boolean = false,
    canSync: Boolean = false
) {
    val isDay = state.range == StatsRange.DAY
    var listOpen by rememberSaveable { mutableStateOf(false) }
    val subtitle = when {
        !isDay -> "Last ${state.range.days} days"
        state.day == state.today -> "Today"
        else -> state.day.format(DAY_SUBTITLE)
    }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Heart rate",
            subtitle = subtitle,
            onBack = onBack
        )
        SyncRefreshBox(isSyncing = isSyncing, enabled = canSync, onSync = onSyncClick, modifier = Modifier.weight(1f)) {
        SwipeSwitcher(StatsRange.entries, state.range, onRangeChange, Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "range", contentType = "toggle") {
                SegmentedToggle(
                    options = StatsRange.entries.map { it to it.label },
                    selected = state.range,
                    onSelect = onRangeChange
                )
            }
            if (isDay) dayItems(state, onDayChange, listOpen) { listOpen = !listOpen } else periodItems(state)
        }
        }
        }
    }
}

private fun LazyListScope.dayItems(
    state: HeartUiState,
    onDayChange: (LocalDate) -> Unit,
    listOpen: Boolean,
    onToggleList: () -> Unit
) {
    // Stored rows are already sanitised on insert; this also guards rows written by older versions.
    val readings = state.dayReadings.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM }
    item(key = "stepper", contentType = "stepper") {
        StepperHeader(
            title = if (state.day == state.today) "Today" else state.day.format(DAY_TITLE),
            onPrevious = { onDayChange(state.day.minusDays(1)) },
            onNext = if (state.day.isBefore(state.today)) ({ onDayChange(state.day.plusDays(1)) }) else null
        )
    }
    if (readings.isEmpty()) {
        item(key = "empty", contentType = "card") {
            EmptyStateCard(
                icon = Icons.Rounded.MonitorHeart,
                color = HeartColor,
                title = "No heart-rate data",
                message = if (state.day == state.today) "Readings come in automatically while the watch is connected." else "The watch has no readings for this day."
            )
        }
        return
    }
    val bpm = readings.map { it.bpm }
    val average = bpm.average().toInt()
    item(key = "headline", contentType = "card") {
        val maxHr = maxHeartRate(state.age)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val recent = remember(readings) { recentBpm(readings, HERO_BARS) }
            SpotHero(
                label = if (state.day == state.today) "Average today" else "Average",
                value = "${countUp(average)}",
                unit = "bpm",
                chip = "${(average * 100 / maxHr)}% of max",
                sub = "Your maximum is about $maxHr bpm at age ${state.age}"
            ) {
                ThinBars(
                    values = recent.map { it.toFloat() },
                    color = LocalSpotlight.current.onAccent,
                    dim = LocalSpotlight.current.onAccentSoft,
                    description = "Last ${recent.size} readings, latest ${recent.lastOrNull() ?: 0} bpm",
                    floor = (recent.minOrNull() ?: 0) - 10f,
                    modifier = Modifier.padding(top = 18.dp).fillMaxWidth().height(64.dp)
                )
            }
            SpotStats(listOf("Max bpm" to "${bpm.max()}", "Min bpm" to "${bpm.min()}", "Readings" to "${readings.size}"))
        }
    }
    if (readings.size >= 2) {
        item(key = "trend", contentType = "card") {
            ChartCard(title = "Trend", trailing = "${readings.size} readings") {
                val values = remember(readings) { bpm.map { it.toFloat() } }
                val outliers = remember(readings) { heartOutliers(bpm) }
                val maxHr = maxHeartRate(state.age)
                val zoneColors = HrZone.entries.map { zoneColor(it) }
                val bands = remember(maxHr, zoneColors) {
                    HrZone.entries.mapIndexed { i, zone ->
                        val (from, to) = zoneBpmRange(zone, maxHr)
                        Triple(from.toFloat(), (to ?: maxHr).toFloat() + 1f, zoneColors[i])
                    }
                }
                val timeFormat = clockFormat()
                LineAreaChart(
                    data = values,
                    color = HeartColor,
                    // A wide floor for the scale, so one low reading doesn't look like a crash.
                    minSpan = 60f,
                    bands = bands,
                    markers = outliers,
                    pointLabel = { i -> "${bpm[i]} bpm at ${formatTime(readings[i].timestamp, timeFormat)}" },
                    description = lineChartDescription(
                        if (state.day == state.today) "Heart rate today" else "Heart rate",
                        values, "bpm"
                    ),
                    xLabels = listOf(
                        formatTime(readings.first().timestamp, clockFormat()),
                        formatTime(readings[readings.size / 2].timestamp, clockFormat()),
                        formatTime(readings.last().timestamp, clockFormat())
                    )
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (outliers.isEmpty()) "Shading shows your heart-rate zones." else "Shading shows your heart-rate zones. Circled readings jump away from both neighbours and may be sensor glitches.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    item(key = "zones", contentType = "card") { ZonesCard(state) }
    item(key = "resting", contentType = "card") { RestingCard(state) }
    listCardItems(
        title = "Recent readings",
        items = readings.asReversed().take(RECENT_READINGS),
        key = { it.timestamp },
        rowContentType = "reading",
        expanded = listOpen,
        onToggle = onToggleList
    ) { rate ->
        ValueRow(
            primary = formatTime(rate.timestamp, clockSecondsFormat()),
            value = "${rate.bpm} bpm",
            valueColor = if (rate.bpm > 100) HeartColor else MaterialTheme.colorScheme.onSurface
        )
    }
}

private const val RECENT_READINGS = 50

/** How many of the latest readings the hero's bars show. */
private const val HERO_BARS = 40

private fun LazyListScope.periodItems(state: HeartUiState) {
    val window = windowOf(state.summaries, state.today, state.range.days)
    val withHr = window.mapNotNull { it.second }.filter { it.avgHeartRate > 0f }
    if (withHr.isEmpty()) {
        item(key = "empty", contentType = "card") {
            EmptyStateCard(
                icon = Icons.Rounded.MonitorHeart,
                color = HeartColor,
                title = "No heart-rate data",
                message = "Daily averages show up here once your watch has synced some days."
            )
        }
        return
    }
    item(key = "headline", contentType = "card") {
        HeadlineMetricCard(
            label = "Average, last ${state.range.days} days",
            value = "${withHr.map { it.avgHeartRate }.average().toInt()}",
            unit = "bpm",
            secondary = listOf(
                "Highest" to "${withHr.maxOf { it.maxHeartRate }} bpm",
                "Lowest" to "${withHr.filter { it.minHeartRate > 0 }.minOfOrNull { it.minHeartRate } ?: 0} bpm"
            )
        )
    }
    item(key = "chart", contentType = "card") {
        val week = state.range == StatsRange.WEEK
        ChartCard(title = "Daily average", trailing = "Resting as a line") {
            BarChart(
                values = window.map { it.second?.avgHeartRate ?: 0f },
                labels = window.map { (d, _) -> if (week) d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } else d.dayOfMonth.toString() },
                color = HeartColor,
                labelEvery = if (week) 1 else 5,
                lineValues = window.map { (_, s) -> s?.restingHeartRate?.takeIf { it > 0 }?.toFloat() },
                lineColor = Color.White,
                description = barChartDescription(
                    "Daily average heart rate, last ${state.range.days} days",
                    window.map { it.second?.avgHeartRate ?: 0f }, "bpm"
                )
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(HeartColor, "Daily average")
                LegendDot(Color.White, "Resting")
            }
        }
    }
    item(key = "resting", contentType = "card") { RestingCard(state) }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ZonesCard(state: HeartUiState) {
    val maxHr = maxHeartRate(state.age)
    val minutes = remember(state.dayReadings, maxHr) { zoneMinutes(state.dayReadings, maxHr) }
    val hasHistory = remember(state.dayReadings) { state.dayReadings.any { it.source != 0 } }
    ChartCard(title = "Heart-rate zones", trailing = "${minutes.values.sum()} min") {
        if (hasHistory) {
            ZoneBars(minutes, maxHr)
        } else {
            Text(
                "Zones are counted from the watch's saved readings, and there are none for this day yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Zones use 208 − 0.7 × age = $maxHr bpm as your max. Each saved reading counts as 10 minutes. Readings below 50% of max aren't shown.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RestingCard(state: HeartUiState) {
    val isDay = state.range == StatsRange.DAY
    val days = if (isDay) 1 else state.range.days
    val end = if (isDay) state.day else state.today

    val current = remember(state.summaries, end, days) {
        windowOf(state.summaries, end, days).mapNotNull { it.second?.restingHeartRate }.filter { it > 0 }
    }
    val before = remember(state.summaries, end, days, isDay) {
        windowOf(state.summaries, end.minusDays(days.toLong()), if (isDay) 7 else days)
            .mapNotNull { it.second?.restingHeartRate }.filter { it > 0 }
    }
    val resting = if (current.isEmpty()) 0 else current.average().toInt()
    val previousAverage = if (before.isEmpty()) null else before.average().toInt()
    val unusualDays = current.count { isUnusualResting(it) }
    val whenText = if (isDay) (if (state.day == state.today) "today" else "on this day") else "on $unusualDays ${if (unusualDays == 1) "day" else "days"}"

    SolarCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            if (isDay) "Resting heart rate" else "Resting heart rate, daily average",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        if (resting > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$resting", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(6.dp))
                Text("bpm", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            }
            restingComparison(
                resting, previousAverage,
                against = if (isDay) PREVIOUS_7_DAYS else "the previous ${state.range.days} days"
            )?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        } else {
            Text(
                "Not enough readings yet to estimate a resting heart rate.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Estimated from the lowest 10% of the day's saved readings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (unusualDays > 0) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(WarnColor.copy(alpha = 0.12f))
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                androidx.compose.material3.Icon(Icons.Rounded.Info, contentDescription = null, tint = WarnColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Unusual resting heart rate $whenText. If this keeps happening, consider checking with a doctor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
