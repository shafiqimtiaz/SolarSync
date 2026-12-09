package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.StepsViewModel
import java.util.Locale

@Composable
fun StepsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: StepsViewModel = hiltViewModel()
) {
    val steps by viewModel.steps.collectAsState()
    val stats by viewModel.stats.collectAsState()

    StepsContent(
        steps = steps,
        stats = stats,
        onBack = onBack,
        onSyncClick = { viewModel.syncSteps() }
    )
}

@Composable
fun StepsContent(
    steps: List<StepEntity>,
    stats: StepsViewModel.StepStats,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
    stepGoal: Int = DEFAULT_STEP_GOAL
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Steps",
            subtitle = "TODAY",
            accent = StepsColor,
            onBack = onBack,
            actions = { SyncButton(isSyncing = false, onClick = onSyncClick, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (steps.isEmpty()) {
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
            } else {
                val ordered = steps.sortedBy { it.timestamp }
                item {
                    HeadlineMetricCard(
                        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                        label = "Total today",
                        value = String.format(Locale.US, "%,d", stats.total),
                        unit = "steps",
                        color = StepsColor,
                        secondary = listOf(
                            "Walk" to String.format(Locale.US, "%,d", stats.walkSteps),
                            "Run" to String.format(Locale.US, "%,d", stats.runSteps),
                            "Avg / hour" to "${stats.avgPerHour.toInt()}"
                        ),
                        extra = {
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { (stats.total / stepGoal.toFloat()).coerceIn(0f, 1f) },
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
                            androidx.compose.material3.Text(
                                text = "${(stats.total * 100 / stepGoal)}% of ${String.format(Locale.US, "%,d", stepGoal)} goal",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
                item {
                    ChartCard(title = "Steps per hour") {
                        BarChart(
                            values = ordered.map { it.steps.toFloat() },
                            labels = ordered.map { String.format(Locale.US, "%02d", it.hour) },
                            color = StepsColor,
                            labelEvery = if (ordered.size > 12) 3 else 1
                        )
                    }
                }
                item {
                    ListCard(title = "Hourly breakdown", items = ordered.reversed().take(50)) { step ->
                        ValueRow(
                            primary = formatTime(step.timestamp, java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                            secondary = if (step.runSteps > 0 || step.walkSteps > 0) "Run ${step.runSteps} · Walk ${step.walkSteps}" else null,
                            value = "${step.steps} steps"
                        )
                    }
                }
            }
        }
    }
}
