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
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import com.solarsync.app.ui.theme.dimmedBar
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.StepsUiState
import com.solarsync.app.viewmodel.StepsViewModel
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
                title = "No steps yet",
                message = "Sync your watch."
            )
        }
        return
    }
    val total = state.todayTotal
    item(key = "headline", contentType = "card") { DayHero(state, currentHour) }
    // Only the numbers the watch actually reported: an all-zero row next to a real total looks broken.
    if (steps.isNotEmpty()) {
        item(key = "figures", contentType = "figures") {
            val walk = steps.sumOf { it.walkSteps }
            val run = steps.sumOf { it.runSteps }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                if (walk > 0 || run > 0) {
                    Figure("Walk", formatCount(walk), modifier = Modifier.weight(1f))
                    Figure("Run", formatCount(run), modifier = Modifier.weight(1f))
                }
                Figure("Per hour", formatCount(steps.sumOf { it.steps } / steps.size), modifier = Modifier.weight(1f))
            }
        }
    }
    item(key = "distance", contentType = "card") { DistanceCaloriesCard(total, state) }
    if (steps.isNotEmpty()) item(key = "sitting", contentType = "card") { SittingStreakCard(steps, currentHour) }
    if (steps.isNotEmpty()) {
        listCardItems(
            title = "By hour",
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

/** The hours the day chart always covers; earlier or later steps widen it. */
private const val CHART_FROM_HOUR = 6
private const val CHART_TO_HOUR = 21

/** Today's accent card: the total, the day hour by hour, and how far the goal is. */
@Composable
private fun DayHero(state: StepsUiState, currentHour: Int) {
    val spot = LocalSpotlight.current
    val total = state.todayTotal
    SpotHero(label = "Today", value = formatCount(countUp(total))) {
        if (state.hourly.isNotEmpty()) {
            val is24h = LocalIs24Hour.current
            val hours = remember(state.hourly, currentHour) { hourlyStepBars(state.hourly, currentHour) }
            val from = minOf(CHART_FROM_HOUR, hours.indexOfFirst { it > 0 }.takeIf { it >= 0 } ?: CHART_FROM_HOUR)
            val shown = (from..maxOf(CHART_TO_HOUR, hours.lastIndex)).toList()
            val values = shown.map { (hours.getOrNull(it) ?: 0).coerceAtMost(MAX_STEPS_PER_HOUR).toFloat() }
            ColumnBars(
                values = values,
                labels = shown.map { hourLabel(it, is24h) },
                color = spot.onAccent,
                dim = dimmedBar(spot.onAccent, spot.accent, spot.onAccent),
                stub = spot.accentDim,
                labelColor = spot.onAccentSoft,
                highlight = values.indices.maxByOrNull { values[it] },
                labelEvery = if (is24h) 3 else 5,
                description = barChartDescription("Steps per hour today", values, "steps"),
                modifier = Modifier.padding(top = 16.dp)
            )
        }
        val progress = goalProgress(total, state.goal)
        val spoken = "${formatCount(total)} of ${formatCount(state.goal)} steps, ${goalPercent(total, state.goal)}% of goal"
        Box(
            Modifier
                .padding(top = 18.dp, bottom = 10.dp)
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(spot.accentDim)
                .semantics { contentDescription = spoken }
        ) {
            if (progress > 0f) Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(spot.onAccent))
        }
        Text(
            if (total >= state.goal) "Goal reached" else "${formatCount(state.goal - total)} to go",
            style = SpotType.strong,
            color = spot.onAccent
        )
    }
}

/** A plain figure: a small label over a value, with no card of its own. */
@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null) {
    Column(modifier.padding(end = 8.dp).semantics(mergeDescendants = true) {}) {
        Text(label, style = SpotType.label, color = LocalSpotlight.current.muted)
        SpotValue(value, unit)
    }
}

private fun LazyListScope.periodItems(state: StepsUiState) {
    val days = state.range.days
    val byDate = stepsByDate(state.summaries, state.today, state.todayTotal)
    val from = state.today.minusDays(days - 1L)
    val stats = periodStats(byDate, from, state.today, state.goal)
    if (stats.daysWithData == 0) {
        item(key = "empty", contentType = "card") {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                color = StepsColor,
                title = "No steps yet",
                message = "Sync your watch."
            )
        }
        return
    }
    val week = state.range == StatsRange.WEEK
    val dates = (0 until days).map { from.plusDays(it.toLong()) }
    item(key = "headline", contentType = "card") {
        val spot = LocalSpotlight.current
        val values = dates.map { (byDate[it] ?: 0).toFloat() }
        SpotHero(
            label = "$days days",
            value = formatCount(countUp(stats.totalSteps)),
            chip = "Goal met ${stats.daysGoalMet} of $days"
        ) {
            ColumnBars(
                values = values,
                labels = dates.map { d ->
                    if (week) d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } else d.dayOfMonth.toString()
                },
                color = spot.onAccent,
                dim = dimmedBar(spot.onAccent, spot.accent, spot.onAccent),
                stub = spot.accentDim,
                labelColor = spot.onAccentSoft,
                highlight = dates.indexOf(stats.bestDay),
                labelEvery = if (week) 1 else 7,
                goal = state.goal.toFloat(),
                height = 170.dp,
                description = barChartDescription("Steps per day, last $days days", values, "steps", state.goal.toFloat()) +
                    ", best day highlighted",
                modifier = Modifier.padding(top = 18.dp)
            )
            HeroFigures(
                listOfNotNull(
                    "Daily average" to formatCount(stats.dailyAverage),
                    stats.bestDay?.let { "Best, ${it.format(BEST_DAY)}" to formatCount(stats.bestSteps) }
                )
            )
        }
    }
    item(key = "distance", contentType = "card") { DistanceCaloriesCard(stats.totalSteps, state) }
}

@Composable
private fun DistanceCaloriesCard(steps: Int, state: StepsUiState) {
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
    SolarCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Figure("Distance", distance, Modifier.weight(1f), unit)
            Figure("Energy", formatCount(caloriesKcal(steps, state.weightKg)), Modifier.weight(1f), "kcal")
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Rounded.Info, contentDescription = "How are these estimated?", tint = LocalSpotlight.current.muted)
            }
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
    SpotCard("Longest sit", Modifier.fillMaxWidth()) {
        if (streak == null) {
            Text(
                if (currentHour > SIT_FROM_HOUR) "None. You kept moving." else "Counts from ${hourLabel(SIT_FROM_HOUR, is24h)}",
                style = SpotType.strong.copy(fontSize = 16.sp),
                color = spot.text
            )
            return@SpotCard
        }
        SpotValue("${streak.hours} h", "${hourLabel(streak.startHour, is24h)}–${hourLabel(streak.startHour + streak.hours, is24h)}")
        Spacer(Modifier.height(14.dp))
        // One capsule per waking hour: the streak in the accent, other quiet hours dim, active hours and the
        // hours still to come as empty track.
        Row(
            Modifier.fillMaxWidth().height(28.dp).semantics {
                contentDescription = "Sitting streak from ${hourLabel(streak.startHour, is24h)} for ${streak.hours} hours"
            },
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (SIT_FROM_HOUR until SIT_TO_HOUR).forEach { h ->
                val inStreak = h in streak.startHour until streak.startHour + streak.hours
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
    }
}
