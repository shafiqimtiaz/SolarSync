package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.repository.SensorRepository.AllTimeStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.HistoryViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryScreen(
    onBack: (() -> Unit)? = null,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val dailySummaries by viewModel.dailySummaries.collectAsState()
    val allTimeStats by viewModel.allTimeStats.collectAsState()

    HistoryContent(
        dailySummaries = dailySummaries,
        allTimeStats = allTimeStats,
        onBack = onBack
    )
}

private const val CHART_DAYS = 14

@Composable
fun HistoryContent(
    dailySummaries: List<DailySummaryEntity>,
    allTimeStats: AllTimeStats,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "History",
            subtitle = "TRENDS",
            accent = SleepColor,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (dailySummaries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        color = SleepColor,
                        title = "No history yet",
                        message = "Daily summaries build up as you sync your watch."
                    )
                }
            } else {
                val chronological = dailySummaries.sortedBy { it.date }
                item {
                    HeadlineMetricCard(
                        icon = Icons.Rounded.Timeline,
                        label = "All-time steps",
                        value = String.format(Locale.US, "%,d", allTimeStats.totalSteps),
                        unit = "steps",
                        color = SleepColor,
                        secondary = listOf(
                            "Best day" to String.format(Locale.US, "%,d", dailySummaries.maxOf { it.totalSteps }),
                            "Avg / day" to String.format(Locale.US, "%,d", dailySummaries.map { it.totalSteps }.average().toInt())
                        )
                    )
                }
                if (chronological.size >= 2) {
                    val recent = chronological.takeLast(CHART_DAYS)
                    item {
                        ChartCard(title = "Steps per day", trailing = "Last ${recent.size} days") {
                            BarChart(
                                values = recent.map { it.totalSteps.toFloat() },
                                labels = recent.map { dayLabel(it.date) },
                                color = StepsColor,
                                labelEvery = 2,
                                goal = DEFAULT_STEP_GOAL.toFloat()
                            )
                        }
                    }
                }
                item {
                    ListCard(title = "Daily summaries", items = dailySummaries) { summary ->
                        ValueRow(
                            primary = longDate(summary.date),
                            secondary = "HR avg ${summary.avgHeartRate.toInt()} bpm · ${summary.activeMinutes} active min",
                            value = "${String.format(Locale.US, "%,d", summary.totalSteps)} steps"
                        )
                    }
                }
            }
        }
    }
}

private fun parseDate(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

private fun dayLabel(date: String): String = parseDate(date)?.dayOfMonth?.toString() ?: date.takeLast(2)

private fun longDate(date: String): String =
    parseDate(date)?.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)) ?: date
