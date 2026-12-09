package com.solarsync.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.domain.*
import com.solarsync.app.repository.SensorRepository.AllTimeStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.TrendsViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TrendsScreen(
    onNavigateToDay: (LocalDate) -> Unit,
    onNavigateToWorkouts: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: TrendsViewModel = hiltViewModel()
) {
    val dailySummaries by viewModel.dailySummaries.collectAsState()
    val allTimeStats by viewModel.allTimeStats.collectAsState()
    val month by viewModel.month.collectAsState()
    val goal by viewModel.stepGoal.collectAsState()

    TrendsContent(
        dailySummaries = dailySummaries,
        allTimeStats = allTimeStats,
        month = month,
        goal = goal,
        onMonthChange = viewModel::setMonth,
        onDayClick = onNavigateToDay,
        onWorkoutsClick = onNavigateToWorkouts,
        onBack = onBack
    )
}

private const val CHART_DAYS = 14

@Composable
fun TrendsContent(
    dailySummaries: List<DailySummaryEntity>,
    allTimeStats: AllTimeStats,
    month: YearMonth,
    goal: Int,
    onMonthChange: (YearMonth) -> Unit,
    onDayClick: (LocalDate) -> Unit,
    onWorkoutsClick: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now()
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Trends",
            subtitle = "HISTORY",
            accent = SleepColor,
            onBack = onBack,
            actions = {
                IconButton(onClick = onWorkoutsClick) {
                    Icon(Icons.Rounded.FitnessCenter, contentDescription = "Workouts")
                }
            }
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
                item { WeeklyReport(compareWeeks(dailySummaries, today)) }
                item {
                    MonthCard(
                        month = month,
                        summaries = dailySummaries,
                        goal = goal,
                        today = today,
                        onMonthChange = onMonthChange,
                        onDayClick = onDayClick
                    )
                }
                item {
                    HeadlineMetricCard(
                        icon = Icons.Rounded.Timeline,
                        label = "All-time steps",
                        value = formatCount(allTimeStats.totalSteps),
                        unit = "steps",
                        color = SleepColor,
                        secondary = listOf(
                            "Best day" to formatCount(dailySummaries.maxOf { it.totalSteps }),
                            "Avg / day" to formatCount(dailySummaries.map { it.totalSteps }.average().toInt())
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
                                goal = goal.toFloat()
                            )
                        }
                    }
                }
                item {
                    ListCard(title = "Daily summaries", items = dailySummaries) { summary ->
                        ValueRow(
                            primary = longDate(summary.date),
                            secondary = "HR avg ${summary.avgHeartRate.toInt()} bpm · ${summary.activeMinutes} active min",
                            value = "${formatCount(summary.totalSteps)} steps",
                            modifier = Modifier.clickable {
                                runCatching { LocalDate.parse(summary.date) }.getOrNull()?.let(onDayClick)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyReport(comparison: WeekComparison) {
    SolarCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle("Weekly report", trailing = "Last 7 days vs the 7 before")
        Spacer(Modifier.height(16.dp))
        ReportRow(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            color = StepsColor,
            label = "Steps",
            value = formatCount(comparison.thisWeek.steps),
            sentence = stepsSentence(comparison)
        )
        ReportDivider()
        ReportRow(
            icon = Icons.Rounded.Bolt,
            color = ActiveColor,
            label = "Active minutes",
            value = "${comparison.thisWeek.activeMinutes} min",
            sentence = activeSentence(comparison)
        )
        ReportDivider()
        ReportRow(
            icon = Icons.Rounded.Favorite,
            color = HeartColor,
            label = "Resting heart rate",
            value = comparison.thisWeek.avgResting?.let { "$it bpm" } ?: "--",
            sentence = restingSentence(comparison) ?: "No resting heart rate recorded this week yet."
        )
    }
}

@Composable
private fun ReportDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun ReportRow(icon: ImageVector, color: Color, label: String, value: String, sentence: String) {
    Row(verticalAlignment = Alignment.Top) {
        IconChip(icon, color)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(2.dp))
            Text(sentence, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun MonthCard(
    month: YearMonth,
    summaries: List<DailySummaryEntity>,
    goal: Int,
    today: LocalDate,
    onMonthChange: (YearMonth) -> Unit,
    onDayClick: (LocalDate) -> Unit
) {
    val progress = remember(summaries, goal) {
        summaries.mapNotNull { s ->
            runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { it to s.totalSteps / goal.toFloat() }
        }.toMap()
    }
    val earliest = remember(summaries) {
        summaries.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.minOrNull()?.let { YearMonth.from(it) }
    }
    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp)) {
        StepperHeader(
            title = monthTitle(month),
            onPrevious = if (earliest != null && month.isAfter(earliest)) ({ onMonthChange(month.minusMonths(1)) }) else null,
            onNext = if (month.isBefore(YearMonth.from(today))) ({ onMonthChange(month.plusMonths(1)) }) else null
        )
        Spacer(Modifier.height(8.dp))
        MonthGrid(month = month, progressByDate = progress, today = today, onDayClick = onDayClick)
        Spacer(Modifier.height(12.dp))
        Text(
            "Each ring fills towards your ${formatCount(goal)}-step goal. Tap a day for details.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

private fun parseDate(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

private fun dayLabel(date: String): String = parseDate(date)?.dayOfMonth?.toString() ?: date.takeLast(2)

private fun longDate(date: String): String =
    parseDate(date)?.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)) ?: date
