package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.domain.*
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.StepsUiState
import com.solarsync.app.viewmodel.StepsViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StepsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: StepsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()

    StepsContent(
        state = state,
        onRangeChange = viewModel::setRange,
        onBack = onBack,
        onSyncClick = { viewModel.syncSteps() }
    )
}

private val BEST_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

@Composable
fun StepsContent(
    state: StepsUiState,
    onRangeChange: (StatsRange) -> Unit,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Steps",
            subtitle = if (state.range == StatsRange.DAY) "TODAY" else "LAST ${state.range.days} DAYS",
            accent = StepsColor,
            onBack = onBack,
            actions = { SyncButton(isSyncing = false, onClick = onSyncClick, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SegmentedToggle(
                    options = StatsRange.entries.map { it to it.label },
                    selected = state.range,
                    onSelect = onRangeChange,
                    accent = StepsColor
                )
            }
            if (state.range == StatsRange.DAY) dayItems(state, onSyncClick) else periodItems(state)
        }
    }
}

private fun LazyListScope.dayItems(state: StepsUiState, onSyncClick: () -> Unit) {
    val steps = state.hourly
    if (steps.isEmpty() && state.todayTotal == 0) {
        item {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                color = StepsColor,
                title = "No steps recorded yet",
                message = "Sync your watch to pull today's activity.",
                actionLabel = "Sync now",
                onAction = onSyncClick
            )
        }
        return
    }
    val total = state.todayTotal
    item {
        HeadlineMetricCard(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            label = "Total today",
            value = formatCount(total),
            unit = "steps",
            color = StepsColor,
            secondary = listOf(
                "Walk" to formatCount(steps.sumOf { it.walkSteps }),
                "Run" to formatCount(steps.sumOf { it.runSteps }),
                "Avg / hour" to "${if (steps.isEmpty()) 0 else steps.sumOf { it.steps } / steps.size}"
            ),
            extra = {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { (total / state.goal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = StepsColor,
                    trackColor = StepsColor.copy(alpha = 0.18f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${total * 100 / state.goal}% of ${formatCount(state.goal)} goal",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
    item { DistanceCaloriesRow(total, state) }
    if (steps.isNotEmpty()) {
        item {
            ChartCard(title = "Steps per hour") {
                BarChart(
                    values = steps.map { it.steps.toFloat() },
                    labels = steps.map { String.format(Locale.US, "%02d", it.hour) },
                    color = StepsColor,
                    labelEvery = if (steps.size > 12) 3 else 1
                )
            }
        }
        item {
            ListCard(title = "Hourly breakdown", items = steps.asReversed().take(50)) { step ->
                ValueRow(
                    primary = formatTime(step.timestamp, DateTimeFormatter.ofPattern("HH:mm")),
                    secondary = if (step.runSteps > 0 || step.walkSteps > 0) "Run ${step.runSteps} · Walk ${step.walkSteps}" else null,
                    value = "${step.steps} steps"
                )
            }
        }
    }
}

private fun LazyListScope.periodItems(state: StepsUiState) {
    val days = state.range.days
    val stepsByDate = state.summaries.mapNotNull { s ->
        runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { it to s.totalSteps }
    }.toMap().toMutableMap()
    stepsByDate[state.today] = maxOf(stepsByDate[state.today] ?: 0, state.todayTotal)
    val from = state.today.minusDays(days - 1L)
    val stats = periodStats(stepsByDate, from, state.today, state.goal)
    if (stats.daysWithData == 0) {
        item {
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
    item {
        HeadlineMetricCard(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            label = "Total, last $days days",
            value = formatCount(stats.totalSteps),
            unit = "steps",
            color = StepsColor,
            secondary = listOf(
                "Daily average" to formatCount(stats.dailyAverage),
                "Best day" to formatCount(stats.bestSteps),
                "Goal met" to "${stats.daysGoalMet} of $days"
            ),
            extra = {
                stats.bestDay?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Best day was ${it.format(BEST_DAY)}. The average counts days with steps recorded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
    item {
        ChartCard(title = "Steps per day", trailing = "Goal ${formatCount(state.goal)}") {
            BarChart(
                values = dates.map { (stepsByDate[it] ?: 0).toFloat() },
                labels = dates.map { d ->
                    if (week) d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } else d.dayOfMonth.toString()
                },
                color = StepsColor,
                labelEvery = if (week) 1 else 5,
                goal = state.goal.toFloat()
            )
        }
    }
    item { DistanceCaloriesRow(stats.totalSteps, state) }
}

@Composable
private fun DistanceCaloriesRow(steps: Int, state: StepsUiState) {
    val (distance, unit) = distanceText(steps, state.heightCm, state.metric)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                icon = Icons.Rounded.Route,
                label = "Distance",
                value = distance,
                unit = unit,
                color = StepsColor,
                subtitle = "Estimate",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StatTile(
                icon = Icons.Rounded.LocalFireDepartment,
                label = "Calories",
                value = formatCount(caloriesKcal(steps, state.weightKg)),
                unit = "kcal",
                color = HeartColor,
                subtitle = "Estimate",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Text(
            text = "Distance is steps × stride, with stride = height × 0.415 (${"%.0f".format(Locale.US, state.heightCm * 0.415)} cm for you). " +
                "Calories are steps × 0.04 × weight ÷ 70. Both are rough estimates.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}
