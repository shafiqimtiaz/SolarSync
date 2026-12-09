package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import com.solarsync.app.domain.MAX_VALID_BPM
import com.solarsync.app.domain.MIN_VALID_BPM
import com.solarsync.app.domain.lineChartDescription
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.formatCount
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.viewmodel.WorkoutsViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WorkoutsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: WorkoutsViewModel = hiltViewModel()
) {
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    WorkoutsContent(workouts = workouts, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsContent(
    workouts: List<WorkoutSummary>?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now()
) {
    // The id survives rotation and process death; the summary itself is looked up again from the list.
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = selectedId?.let { id -> workouts?.firstOrNull { it.workout.id == id } }

    selected?.let { summary ->
        ModalBottomSheet(
            onDismissRequest = { selectedId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            WorkoutDetailContent(summary, today, modifier = Modifier.padding(horizontal = ScreenGutter).padding(bottom = 32.dp))
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Workouts", subtitle = "FROM YOUR WATCH", accent = ActiveColor, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (workouts != null && workouts.isEmpty()) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.FitnessCenter,
                        color = ActiveColor,
                        title = "No workouts yet",
                        message = "Start a workout on your watch (Sport menu) and it will show up here."
                    )
                }
            }
            items(workouts.orEmpty(), key = { it.workout.id }, contentType = { "workout" }) { summary ->
                WorkoutCard(summary, today, onClick = { selectedId = summary.workout.id })
            }
        }
    }
}

internal fun workoutWhen(startMs: Long, today: LocalDate): String {
    val start = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault())
    val time = start.format(WORKOUT_CLOCK)
    val day = start.toLocalDate()
    return when (day) {
        today -> "Today, $time"
        today.minusDays(1) -> "Yesterday, $time"
        else -> "${day.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH))}, $time"
    }
}

@Composable
internal fun WorkoutCard(
    summary: WorkoutSummary,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val stats = summary.stats
    SolarCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconChip(Icons.Rounded.FitnessCenter, ActiveColor, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(summary.workout.sportName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    workoutWhen(summary.workout.startTime, today),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        MetricRow(
            listOf(
                "Duration" to if (stats.inProgress) "In progress" else durationText(stats.durationMin),
                "Avg HR" to (stats.avgHr?.let { "$it bpm" } ?: "--"),
                "Steps" to formatCount(stats.steps)
            )
        )
    }
}

/** Equal-width columns of a small label over a value. */
@Composable
internal fun MetricRow(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth()) {
        items.forEach { (label, value) ->
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun WorkoutDetailContent(summary: WorkoutSummary, today: LocalDate, modifier: Modifier = Modifier) {
    val stats = summary.stats
    val hr = remember(summary.heartRates) { summary.heartRates.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM } }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(summary.workout.sportName, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                workoutWhen(summary.workout.startTime, today),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        MetricRow(
            listOf(
                "Duration" to if (stats.inProgress) "In progress" else durationText(stats.durationMin),
                "Steps" to formatCount(stats.steps)
            )
        )
        MetricRow(
            listOf(
                "Average HR" to (stats.avgHr?.let { "$it bpm" } ?: "--"),
                "Max HR" to (stats.maxHr?.let { "$it bpm" } ?: "--")
            )
        )
        if (hr.size >= 2) {
            val end = summary.workout.endTime ?: hr.last().timestamp
            val values = remember(hr) { hr.map { it.bpm.toFloat() } }
            LineAreaChart(
                data = values,
                description = lineChartDescription("Heart rate during workout", values, "bpm"),
                color = HeartColor,
                height = 160.dp,
                xLabels = listOf(
                    formatTime(hr.first().timestamp, WORKOUT_CLOCK),
                    formatTime(end, WORKOUT_CLOCK)
                )
            )
        } else {
            Text(
                "No heart-rate readings were saved during this workout.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "Heart rate and steps are counted between the start and end the watch reported.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val WORKOUT_CLOCK = DateTimeFormatter.ofPattern("HH:mm")
