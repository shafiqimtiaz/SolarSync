package com.solarsync.app.ui.screens

import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.hourLabel
import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.domain.*
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.StepsUiState
import com.solarsync.app.viewmodel.StepsViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StepsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: StepsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val canSync by viewModel.canSync.collectAsStateWithLifecycle()

    StepsContent(
        state = state,
        onRangeChange = viewModel::setRange,
        onBack = onBack,
        onSyncClick = { viewModel.syncSteps() },
        isSyncing = isSyncing,
        canSync = canSync
    )
}

private val BEST_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

@Composable
fun StepsContent(
    state: StepsUiState,
    onRangeChange: (StatsRange) -> Unit,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSyncing: Boolean = false,
    canSync: Boolean = false,
    currentHour: Int = LocalTime.now().hour
) {
    var listOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Steps",
            subtitle = if (state.range == StatsRange.DAY) "Today" else "Last ${state.range.days} days",
            onBack = onBack
        )
        SyncRefreshBox(isSyncing = isSyncing, enabled = canSync, onSync = onSyncClick, modifier = Modifier.weight(1f)) {
        SwipeSwitcher(StatsRange.entries, state.range, onRangeChange, Modifier.fillMaxSize()) {
        LazyColumn(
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
            if (state.range == StatsRange.DAY) dayItems(state, currentHour, listOpen) { listOpen = !listOpen } else periodItems(state)
        }
        }
        }
    }
}

private fun LazyListScope.dayItems(
    state: StepsUiState,
    currentHour: Int,
    listOpen: Boolean,
    onToggleList: () -> Unit
) {
    val steps = state.hourly
    if (steps.isEmpty() && state.todayTotal == 0) {
        item(key = "empty", contentType = "card") {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                color = StepsColor,
                title = "No steps recorded yet",
                message = "Steps come in automatically while the watch is connected."
            )
        }
        return
    }
    val total = state.todayTotal
    item(key = "headline", contentType = "card") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SpotHero(
                label = "Steps",
                value = formatCount(countUp(total)),
                chip = "${goalPercent(total, state.goal)}% of goal",
                sub = if (total >= state.goal) "Goal reached" else "${formatCount(state.goal - total)} to go · goal ${formatCount(state.goal)}"
            ) {
                HeroMeter(goalProgress(total, state.goal), "${formatCount(total)} of ${formatCount(state.goal)} steps")
            }
            // Only the numbers the watch actually reported: an all-zero row next to a real total looks broken.
            SpotStats(buildList {
                val walk = steps.sumOf { it.walkSteps }
                val run = steps.sumOf { it.runSteps }
                if (walk > 0 || run > 0) {
                    add("Walk" to formatCount(walk))
                    add("Run" to formatCount(run))
                }
                if (steps.isNotEmpty()) add("Avg / hour" to formatCount(steps.sumOf { it.steps } / steps.size))
            })
        }
    }
    item(key = "chart", contentType = "card") {
        ChartCard(title = "Steps per hour") {
            if (steps.isEmpty()) {
                Text(
                    "Hourly bars appear once the watch saves its hourly history. Today's total comes from the watch's live counter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val bars = remember(steps, currentHour) { hourlyStepBars(steps, currentHour) }
                val values = remember(bars) { bars.map { it.coerceIn(0, MAX_STEPS_PER_HOUR).toFloat() } }
                BarChart(
                    values = values,
                    labels = LocalIs24Hour.current.let { is24h -> remember(bars, is24h) { bars.indices.map { hourLabel(it, is24h) } } },
                    color = StepsColor,
                    labelEvery = if (bars.size > 12) 3 else 1,
                    description = barChartDescription("Steps per hour today", values, "steps")
                )
            }
        }
    }
    if (steps.isNotEmpty()) item(key = "sitting", contentType = "card") { SittingStreakCard(steps, currentHour) }
    item(key = "distance", contentType = "card") { DistanceCaloriesRow(total, state) }
    if (steps.isNotEmpty()) {
        listCardItems(
            title = "Hourly breakdown",
            items = steps.asReversed().take(HOURLY_ROWS),
            key = { it.timestamp },
            rowContentType = "hour",
            expanded = listOpen,
            onToggle = onToggleList
        ) { step ->
            ValueRow(
                primary = formatTime(step.timestamp, clockFormat()),
                secondary = if (step.runSteps > 0 || step.walkSteps > 0) "Run ${step.runSteps} · Walk ${step.walkSteps}" else null,
                value = "${step.steps} steps"
            )
        }
    }
}

private const val HOURLY_ROWS = 50

private fun LazyListScope.periodItems(state: StepsUiState) {
    val days = state.range.days
    val stepsByDate = state.summaries.mapNotNull { s ->
        runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { it to s.totalSteps }
    }.toMap().toMutableMap()
    stepsByDate[state.today] = maxOf(stepsByDate[state.today] ?: 0, state.todayTotal)
    val from = state.today.minusDays(days - 1L)
    val stats = periodStats(stepsByDate, from, state.today, state.goal)
    if (stats.daysWithData == 0) {
        item(key = "empty", contentType = "card") {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                color = StepsColor,
                title = "No steps recorded yet",
                message = "Daily totals show up here once your watch has synced some days."
            )
        }
        return
    }
    val week = state.range == StatsRange.WEEK
    val dates = (0 until days).map { from.plusDays(it.toLong()) }
    item(key = "headline", contentType = "card") {
        HeadlineMetricCard(
            label = "Total, last $days days",
            value = formatCount(stats.totalSteps),
            unit = "steps",
            chip = "Goal met ${stats.daysGoalMet} of $days",
            sub = stats.bestDay?.let { "Best day was ${it.format(BEST_DAY)}. The average counts days with steps recorded." },
            secondary = listOf(
                "Daily average" to formatCount(stats.dailyAverage),
                "Best day" to formatCount(stats.bestSteps)
            ),
            extra = {
                ThinBars(
                    values = dates.map { (stepsByDate[it] ?: 0).toFloat() },
                    color = LocalSpotlight.current.onAccent,
                    dim = LocalSpotlight.current.onAccentSoft,
                    highlight = dates.indexOf(stats.bestDay),
                    description = "Steps per day, best day highlighted",
                    barWidth = if (week) 14.dp else 5.dp,
                    modifier = Modifier.padding(top = 18.dp).fillMaxWidth().height(56.dp)
                )
            }
        )
    }
    item(key = "chart", contentType = "card") {
        ChartCard(title = "Steps per day", trailing = "Goal ${formatCount(state.goal)}") {
            BarChart(
                values = dates.map { (stepsByDate[it] ?: 0).toFloat() },
                labels = dates.map { d ->
                    if (week) d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } else d.dayOfMonth.toString()
                },
                color = StepsColor,
                labelEvery = if (week) 1 else 5,
                goal = state.goal.toFloat(),
                description = barChartDescription(
                    "Steps per day, last $days days",
                    dates.map { (stepsByDate[it] ?: 0).toFloat() }, "steps", state.goal.toFloat()
                )
            )
        }
    }
    item(key = "distance", contentType = "card") { DistanceCaloriesRow(stats.totalSteps, state) }
}

@Composable
private fun DistanceCaloriesRow(steps: Int, state: StepsUiState) {
    val (distance, unit) = distanceText(steps, state.heightCm, state.metric)
    var showInfo by rememberSaveable { mutableStateOf(false) }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("How these are estimated") },
            text = {
                Text(
                    "Distance is steps × stride, with stride = height × 0.415 (${"%.0f".format(Locale.US, state.heightCm * 0.415)} cm for you). " +
                        "Calories are steps × 0.04 × weight ÷ 70. Both are rough estimates."
                )
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("OK") } }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                label = "Distance",
                value = distance,
                unit = unit,
                color = StepsColor,
                subtitle = "Estimate",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StatTile(
                label = "Calories",
                value = formatCount(caloriesKcal(steps, state.weightKg)),
                unit = "kcal",
                color = HeartColor,
                subtitle = "Estimate",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        TextButton(onClick = { showInfo = true }) {
            Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("How are these estimated?", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Waking hours the sitting streak looks at: hourly steps are all there is, so a fixed day stands in for wake and bed. */
private const val SIT_FROM_HOUR = 7
private const val SIT_TO_HOUR = 22

/** Today's longest run of waking hours with almost no steps, up to the hour now under way. */
@Composable
private fun SittingStreakCard(rows: List<com.solarsync.app.data.entity.StepEntity>, currentHour: Int) {
    val spot = LocalSpotlight.current
    val streak = remember(rows, currentHour) {
        val byHour = rows.groupBy { it.hour }.mapValues { (_, r) -> r.sumOf { it.steps } }
        longestSittingStreak(byHour, SIT_FROM_HOUR, minOf(currentHour, SIT_TO_HOUR))
    }
    val is24h = LocalIs24Hour.current
    val byHour = remember(rows) { rows.groupBy { it.hour }.mapValues { (_, r) -> r.sumOf { it.steps } } }
    SpotCard("Longest sitting streak", Modifier.fillMaxWidth()) {
        if (streak == null) {
            SpotValue("None")
        } else {
            SpotValue("${streak.hours} h", "${hourLabel(streak.startHour, is24h)}–${hourLabel(streak.startHour + streak.hours, is24h)}")
        }
        Spacer(Modifier.height(14.dp))
        // One capsule per waking hour: the streak in the accent, other quiet hours dim, active hours and the
        // hours still to come as empty track.
        Row(
            Modifier.fillMaxWidth().height(28.dp).semantics {
                contentDescription = streak?.let { "Sitting streak from ${hourLabel(it.startHour, is24h)} for ${it.hours} hours" } ?: "No sitting streak"
            },
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (SIT_FROM_HOUR until SIT_TO_HOUR).forEach { h ->
                val inStreak = streak != null && h in streak.startHour until streak.startHour + streak.hours
                val past = h < currentHour
                val quiet = past && (byHour[h] ?: 0) < 100
                val shape = CircleShape
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(shape).then(
                        when {
                            inStreak -> Modifier.background(spot.accentInk)
                            quiet -> Modifier.background(spot.muted.copy(alpha = 0.5f))
                            past -> Modifier.background(spot.tile)
                            else -> Modifier.border(1.dp, spot.tile, shape)
                        }
                    )
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(hourLabel(SIT_FROM_HOUR, is24h), style = SpotType.foot, color = spot.muted, modifier = Modifier.weight(1f))
            Text(hourLabel(SIT_TO_HOUR, is24h), style = SpotType.foot, color = spot.muted)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Hours in a row under 100 steps. A short walk each hour breaks it up.",
            style = SpotType.label, color = spot.muted
        )
    }
}
