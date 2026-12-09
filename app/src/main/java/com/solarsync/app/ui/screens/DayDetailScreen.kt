package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.domain.*
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.DayDetailUiState
import com.solarsync.app.viewmodel.DayDetailViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DayDetailScreen(
    onBack: () -> Unit,
    viewModel: DayDetailViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { DayDetailContent(it, onBack) }
}

@Composable
fun DayDetailContent(state: DayDetailUiState, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val steps = state.summary?.totalSteps ?: 0
    val hr = remember(state.heartRates) { state.heartRates.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM } }
    val nothing = steps == 0 && hr.isEmpty() && state.workouts.isEmpty()
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = state.date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)),
            subtitle = state.date.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)).uppercase(Locale.ENGLISH),
            accent = SleepColor,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (nothing) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        color = SleepColor,
                        title = "Nothing recorded",
                        message = "The watch has no data for this day."
                    )
                }
                return@LazyColumn
            }
            item(key = "steps", contentType = "card") {
                val (distance, unit) = distanceText(steps, state.heightCm, state.metric)
                HeadlineMetricCard(
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    label = "Steps",
                    value = formatCount(steps),
                    unit = "steps",
                    color = StepsColor,
                    secondary = listOf(
                        "Distance (est.)" to "$distance $unit",
                        "Calories (est.)" to "${formatCount(caloriesKcal(steps, state.weightKg))} kcal",
                        "Active" to "${state.summary?.activeMinutes ?: 0} min"
                    ),
                    extra = {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { goalProgress(steps, state.goal) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = StepsColor,
                            trackColor = StepsColor.copy(alpha = 0.18f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${goalPercent(steps, state.goal)}% of ${formatCount(state.goal)} goal",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
            if (hr.isNotEmpty()) {
                item(key = "heart", contentType = "card") {
                    val summary = state.summary
                    ChartCard(title = "Heart rate", trailing = "${hr.size} readings") {
                        MetricRow(
                            listOf(
                                "Average" to "${hr.map { it.bpm }.average().toInt()}",
                                "Lowest" to "${hr.minOf { it.bpm }}",
                                "Highest" to "${hr.maxOf { it.bpm }}",
                                "Resting" to (summary?.restingHeartRate?.takeIf { it > 0 }?.toString() ?: "--")
                            )
                        )
                        if (hr.size >= 2) {
                            Spacer(Modifier.height(16.dp))
                            val values = remember(hr) { hr.map { it.bpm.toFloat() } }
                            LineAreaChart(
                                data = values,
                                description = lineChartDescription("Heart rate", values, "bpm"),
                                color = HeartColor,
                                height = 150.dp,
                                xLabels = listOf(
                                    formatTime(hr.first().timestamp, DateTimeFormatter.ofPattern("HH:mm")),
                                    formatTime(hr.last().timestamp, DateTimeFormatter.ofPattern("HH:mm"))
                                )
                            )
                        }
                    }
                }
            }
            if (state.workouts.isNotEmpty()) {
                item(key = "workouts-title", contentType = "title") { SectionTitle("Workouts") }
                items(state.workouts, key = { it.workout.id }, contentType = { "workout" }) { WorkoutCard(it, state.date) }
            }
        }
    }
}
