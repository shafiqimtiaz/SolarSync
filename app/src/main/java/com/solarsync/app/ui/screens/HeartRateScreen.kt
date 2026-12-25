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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.solarsync.app.data.entity.HeartRateEntity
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.domain.*
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.LocalSpotlight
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

internal fun formatTime(millis: Long, formatter: DateTimeFormatter): String =
    formatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** Daily summaries for the [days] days ending at [end], as one entry per calendar day (null = no row). */
internal fun windowOf(summaries: List<DailySummaryEntity>, end: LocalDate, days: Int): List<Pair<LocalDate, DailySummaryEntity?>> {
    val byDate = summaries.mapNotNull { s -> s.date.toLocalDateOrNull()?.let { it to s } }.toMap()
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
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Heart rate",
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
                message = if (state.day == state.today) "Sync your watch." else null
            )
        }
        return
    }
    val bpm = readings.map { it.bpm }
    item(key = "headline", contentType = "card") {
        // No gap: the chart keeps its own blank line for the picked reading.
        Column {
            Headline(bpm.average().toInt(), figures = listOf("Max" to "${bpm.max()}", "Min" to "${bpm.min()}"))
            if (readings.size >= 2) DayLine(state, readings, bpm)
        }
    }
    item(key = "zones", contentType = "card") { ZonesCard(state) }
    item(key = "resting", contentType = "card") { RestingCard(state) }
    listCardItems(
        title = "Readings",
        trailing = "${readings.size}",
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

/** The average, straight on the ground, with its two companion figures beside it. */
@Composable
private fun Headline(value: Int, figures: List<Pair<String, String>>) {
    val spot = LocalSpotlight.current
    val main: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.semantics(mergeDescendants = true) {}) {
            Text("Average", style = SpotType.label, color = spot.muted)
            Row {
                Text("${countUp(value)}", style = SpotType.display, color = spot.text, maxLines = 1, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(6.dp))
                Text("bpm", style = SpotType.strong.copy(fontSize = 16.sp), color = spot.muted, modifier = Modifier.alignByBaseline())
            }
        }
    }
    val figure: @Composable (Pair<String, String>) -> Unit = { (name, v) ->
        Row(Modifier.semantics(mergeDescendants = true) {}) {
            Text(name, style = SpotType.label, color = spot.muted, modifier = Modifier.alignByBaseline())
            Spacer(Modifier.width(8.dp))
            Text(v, style = SpotType.value, color = spot.text, modifier = Modifier.alignByBaseline())
        }
    }
    // Large system text puts the figures under the number instead of squeezing both.
    if (LocalDensity.current.fontScale > 1.3f) {
        Column {
            main(Modifier)
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) { figures.forEach { figure(it) } }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            main(Modifier.weight(1f))
            Column(Modifier.padding(bottom = 14.dp), horizontalAlignment = Alignment.End) { figures.forEach { figure(it) } }
        }
    }
}

/** The day's line: full width on the ground, over the zone bands. */
@Composable
private fun DayLine(state: HeartUiState, readings: List<HeartRateEntity>, bpm: List<Int>) {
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
    Column {
        LineAreaChart(
            data = values,
            color = HeartColor,
            height = 260.dp,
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
                formatTime(readings.first().timestamp, timeFormat),
                formatTime(readings.last().timestamp, timeFormat)
            )
        )
        if (outliers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Circled: possible glitches", style = SpotType.foot, color = LocalSpotlight.current.muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.periodItems(state: HeartUiState) {
    val window = windowOf(state.summaries, state.today, state.range.days)
    val withHr = window.mapNotNull { it.second }.filter { it.avgHeartRate > 0f }
    if (withHr.isEmpty()) {
        item(key = "empty", contentType = "card") {
            EmptyStateCard(
                icon = Icons.Rounded.MonitorHeart,
                color = HeartColor,
                title = "No heart-rate data",
                message = "Sync your watch."
            )
        }
        return
    }
    val lowest = withHr.filter { it.minHeartRate > 0 }.minOfOrNull { it.minHeartRate } ?: 0
    val highest = withHr.maxOf { it.maxHeartRate }
    item(key = "headline", contentType = "card") {
        val week = state.range == StatsRange.WEEK
        val averages = window.map { it.second?.avgHeartRate ?: 0f }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Headline(
                value = withHr.map { it.avgHeartRate }.average().toInt(),
                figures = listOf("Max" to "$highest", "Min" to "$lowest")
            )
            RangeChart(
                days = window.map { (_, s) ->
                    s?.takeIf { it.avgHeartRate > 0f }?.let {
                        DayRange(
                            low = if (it.minHeartRate > 0) it.minHeartRate.toFloat() else it.avgHeartRate,
                            high = maxOf(it.maxHeartRate.toFloat(), it.avgHeartRate),
                            average = it.avgHeartRate
                        )
                    }
                },
                line = window.map { (_, s) -> s?.restingHeartRate?.takeIf { it > 0 }?.toFloat() },
                labels = window.map { (d, _) -> if (week) d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } else d.dayOfMonth.toString() },
                color = HeartColor,
                labelEvery = if (week) 1 else 5,
                description = lineChartDescription(
                    "Daily average heart rate, last ${state.range.days} days",
                    averages.filter { it > 0f }, "bpm"
                ) + ", lowest $lowest, highest $highest"
            )
            val spot = LocalSpotlight.current
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendItem("Range") { Box(Modifier.size(width = 8.dp, height = 16.dp).clip(CircleShape).background(spot.heart)) }
                LegendItem("Average") {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(spot.heart), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(spot.ground))
                    }
                }
                LegendItem("Resting") { Box(Modifier.size(width = 16.dp, height = 2.dp).background(spot.text)) }
            }
        }
    }
    item(key = "resting", contentType = "card") { RestingCard(state) }
}

@Composable
private fun LegendItem(label: String, swatch: @Composable () -> Unit) {
    Row(Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        swatch()
        Spacer(Modifier.width(6.dp))
        Text(label, style = SpotType.foot, color = LocalSpotlight.current.muted)
    }
}

@Composable
private fun ZonesCard(state: HeartUiState) {
    val maxHr = maxHeartRate(state.age)
    val minutes = remember(state.dayReadings, maxHr) { zoneMinutes(state.dayReadings, maxHr) }
    val hasHistory = remember(state.dayReadings) { state.dayReadings.any { it.source != 0 } }
    ChartCard(title = "Zones", trailing = "Max $maxHr") {
        if (hasHistory) {
            ZoneBars(minutes, maxHr)
        } else {
            Text("No saved readings", style = SpotType.label, color = LocalSpotlight.current.muted)
        }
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

    val spot = LocalSpotlight.current
    SolarCard(modifier = Modifier.fillMaxWidth(), containerColor = spot.heartCard) {
        Text("Resting", style = SpotType.label, color = spot.muted)
        if (resting > 0) {
            SpotValue("$resting", "bpm", Modifier.padding(vertical = 2.dp), style = SpotType.big)
            restingComparison(resting, previousAverage, against = if (isDay) "usual" else "before")?.let {
                Text(it.removeSuffix("."), style = SpotType.label, color = spot.text)
            }
        } else {
            Spacer(Modifier.height(6.dp))
            Text("Not enough readings", style = SpotType.label, color = spot.text)
        }
        if (unusualDays > 0) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(spot.ground).padding(14.dp)) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = spot.heart, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Unusual $whenText. See a doctor if it continues.",
                    style = SpotType.label,
                    color = spot.text
                )
            }
        }
    }
}
