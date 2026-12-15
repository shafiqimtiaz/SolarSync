package com.solarsync.app.ui.screens

import com.solarsync.app.domain.weekdayRhythm
import com.solarsync.app.domain.stepsTrendPercent
import com.solarsync.app.domain.rollingAverage
import com.solarsync.app.domain.activityHeatmap
import com.solarsync.app.data.entity.StepEntity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.domain.*
import com.solarsync.app.repository.SensorRepository.AllTimeStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.ui.theme.LocalSpotlight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import com.solarsync.app.viewmodel.InsightsUiState
import com.solarsync.app.viewmodel.InsightsViewModel
import com.solarsync.app.viewmodel.TrendsViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TrendsScreen(
    onNavigateToDay: (LocalDate) -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: TrendsViewModel = hiltViewModel(),
    insightsViewModel: InsightsViewModel = hiltViewModel()
) {
    val insights by insightsViewModel.state.collectAsStateWithLifecycle()
    val dailySummaries by viewModel.dailySummaries.collectAsStateWithLifecycle()
    val allTimeStats by viewModel.allTimeStats.collectAsStateWithLifecycle()
    val month by viewModel.month.collectAsStateWithLifecycle()
    val goal by viewModel.stepGoal.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val nights by viewModel.nights.collectAsStateWithLifecycle()
    val hourly by viewModel.hourlySteps.collectAsStateWithLifecycle()

    TrendsContent(
        nights = nights,
        hourly = hourly,
        dailySummaries = dailySummaries,
        allTimeStats = allTimeStats,
        month = month,
        goal = goal,
        onMonthChange = viewModel::setMonth,
        onDayClick = onNavigateToDay,
        onBack = onBack,
        today = today,
        insights = insights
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
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    insights: InsightsUiState = InsightsUiState(),
    nights: List<SleepNight> = emptyList(),
    hourly: List<StepEntity> = emptyList()
) {
    var listOpen by rememberSaveable { mutableStateOf(false) }
    val comparison = remember(dailySummaries, today) { compareWeeks(dailySummaries, today) }
    val sorted = remember(dailySummaries) { dailySummaries.sortedBy { it.date } }
    val recent = remember(sorted) { sorted.takeLast(CHART_DAYS) }
    val average = remember(sorted) { rollingAverage(sorted.map { it.totalSteps.toFloat() }).takeLast(CHART_DAYS) }
    val heatmap = remember(hourly, today) { activityHeatmap(hourly, today) }
    val stepsByDate = remember(dailySummaries) {
        dailySummaries.mapNotNull { s -> parseDate(s.date)?.let { it to s.totalSteps } }.toMap()
    }
    val rhythm = remember(stepsByDate, nights, today) { weekdayRhythm(stepsByDate, nights, today) }
    val trend = remember(stepsByDate, today) { stepsTrendPercent(stepsByDate, today) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Trends",
            subtitle = "History",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (dailySummaries.isEmpty()) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        color = SleepColor,
                        title = "No history yet",
                        message = "Daily summaries build up while the watch is connected."
                    )
                }
            } else {
                item(key = "all-time", contentType = "card") {
                    HeadlineMetricCard(
                        label = "All-time steps",
                        value = formatCount(allTimeStats.totalSteps),
                        unit = "steps",
                        secondary = listOf(
                            "Best day" to formatCount(dailySummaries.maxOf { it.totalSteps }),
                            "Avg / day" to formatCount(dailySummaries.map { it.totalSteps }.average().toInt())
                        )
                    )
                }
                item(key = "story", contentType = "card") { WeeklyStoryCard(stepsByDate, nights, today, goal) }
                item(key = "weekly", contentType = "card") { WeeklyReport(comparison) }
                item(key = "off-pattern", contentType = "card") { OffPatternCard(stepsByDate, nights, today, onDayClick) }
                heatmap?.let { map -> item(key = "move", contentType = "card") { ActivityHeatmapCard(map) } }
                if (rhythm.count { it.steps != null } >= 3) {
                    item(key = "rhythm", contentType = "card") { WeekdayRhythmCard(rhythm) }
                }
                item(key = "month", contentType = "card") {
                    MonthCard(
                        month = month,
                        summaries = dailySummaries,
                        goal = goal,
                        today = today,
                        onMonthChange = onMonthChange,
                        onDayClick = onDayClick
                    )
                }
                if (recent.size >= 2) {
                    item(key = "chart", contentType = "card") {
                        val values = remember(recent) { recent.map { it.totalSteps.toFloat() } }
                        ChartCard(title = "Steps per day", trailing = "Last ${recent.size} days") {
                            BarChart(
                                values = values,
                                labels = remember(recent) { recent.map { dayLabel(it.date) } },
                                color = StepsColor,
                                labelEvery = 2,
                                goal = goal.toFloat(),
                                lineValues = average,
                                lineColor = LocalSpotlight.current.text,
                                description = barChartDescription("Steps per day, last ${recent.size} days", values, "steps", goal.toFloat())
                            )
                            StepsTrendLegend(trend)
                        }
                    }
                val week = insights.week
                if (insights.hasData && week != null) {
                    item(key = "highlights", contentType = "card") { HighlightsCard(insights, week) }
                    item(key = "zones", contentType = "card") { WeekZonesCard(insights) }
                }
                }
                listCardItems(
                    title = "Daily summaries",
                    items = dailySummaries,
                    key = { it.date },
                    rowContentType = "day",
                    expanded = listOpen,
                    onToggle = { listOpen = !listOpen }
                ) { summary ->
                    ValueRow(
                        primary = longDate(summary.date),
                        secondary = "HR avg ${summary.avgHeartRate.toInt()} bpm · ${summary.activeMinutes} active min",
                        value = "${formatCount(summary.totalSteps)} steps",
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(onClickLabel = "Open day") {
                                parseDate(summary.date)?.let(onDayClick)
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyReport(comparison: WeekComparison) {
    // Without a week before there is nothing to compare: say so once instead of on every row.
    val canCompare = comparison.lastWeek.daysWithData > 0
    SolarCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle("Weekly report", trailing = "Last 7 days")
        if (!canCompare) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Comparisons with the week before start after 2 weeks of data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(16.dp))
        ReportRow(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            color = StepsColor,
            label = "Steps",
            value = formatCount(comparison.thisWeek.steps),
            sentence = if (canCompare) stepsSentence(comparison) else null
        )
        ReportDivider()
        ReportRow(
            icon = Icons.Rounded.Bolt,
            color = ActiveColor,
            label = "Active minutes",
            value = "${comparison.thisWeek.activeMinutes} min",
            sentence = if (canCompare) activeSentence(comparison) else null
        )
        ReportDivider()
        ReportRow(
            icon = Icons.Rounded.Favorite,
            color = HeartColor,
            label = "Resting heart rate",
            value = comparison.thisWeek.avgResting?.let { "$it bpm" } ?: "--",
            sentence = when {
                comparison.thisWeek.avgResting == null -> "No resting heart rate recorded this week yet."
                canCompare -> restingSentence(comparison)
                else -> null
            }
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
private fun ReportRow(icon: ImageVector, color: Color, label: String, value: String, sentence: String?) {
    Row(verticalAlignment = if (sentence == null) Alignment.CenterVertically else Alignment.Top) {
        IconChip(icon, color = color)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
            }
            if (sentence != null) {
                Spacer(Modifier.height(2.dp))
                Text(sentence, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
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
            parseDate(s.date)?.let { it to goalProgress(s.totalSteps, goal) }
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
            "Each ring fills towards your ${formatCount(goal)}-step goal. Dashed days have no data. Tap a day for details.",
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

/** The week in a few plain sentences: a lead line, then the rest as short bullets. */
@Composable
private fun WeeklyStoryCard(steps: Map<LocalDate, Int>, nights: List<SleepNight>, today: LocalDate, goal: Int) {
    val spot = LocalSpotlight.current
    val story = remember(steps, nights, today, goal) { weeklyStory(steps, nights, today, goal) }
    val from = today.minusDays(6)
    val range = "${from.format(STORY_DATE)} – ${today.format(STORY_DATE)}"
    SpotCard(
        if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) "Sunday recap" else "Your week so far",
        Modifier.fillMaxWidth(),
        trailing = { Text(range, style = SpotType.foot, color = spot.muted) }
    ) {
        Spacer(Modifier.height(2.dp))
        story.firstOrNull()?.let {
            Text(it, style = SpotType.value.copy(fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = 0.sp), color = spot.text)
        }
        story.drop(1).forEach { line ->
            Spacer(Modifier.height(10.dp))
            Row {
                Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(spot.accentInk))
                Spacer(Modifier.width(10.dp))
                Text(line, style = MaterialTheme.typography.bodyMedium, color = spot.muted)
            }
        }
    }
}

private val STORY_DATE = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

/** Recent days that were far from the usual: few or many steps, a short night, a late bedtime. */
@Composable
private fun OffPatternCard(steps: Map<LocalDate, Int>, nights: List<SleepNight>, today: LocalDate, onDayClick: (LocalDate) -> Unit) {
    val spot = LocalSpotlight.current
    val days = remember(steps, nights, today) { offPatternDays(steps, nights, today) }
    SpotCard(
        "Off-pattern days",
        Modifier.fillMaxWidth(),
        trailing = { Text(if (days.isEmpty()) "Last 7 days" else "${days.size} this week", style = SpotType.foot, color = spot.muted) }
    ) {
        if (days.isEmpty()) {
            Text(
                "Nothing unusual this week. Each day is compared with your last four weeks once a week of data is in.",
                style = SpotType.label, color = spot.muted
            )
            return@SpotCard
        }
        days.forEach { day ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClickLabel = "Open day") { onDayClick(day.date) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(spot.tile), contentAlignment = Alignment.Center) {
                    Text(day.date.dayOfMonth.toString(), style = SpotType.strong.copy(fontSize = 16.sp), color = spot.text)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        day.date.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())),
                        style = SpotType.strong.copy(fontSize = 15.sp),
                        color = spot.text
                    )
                    day.reasons.forEach { reason ->
                        Text(reason.replaceFirstChar { it.uppercase() }, style = SpotType.foot.copy(fontSize = 12.sp), color = spot.muted)
                    }
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = spot.muted)
            }
        }
    }
}

/** The 7-day average line's key, and how the last week compares with the 4 weeks before it. */
@Composable
private fun StepsTrendLegend(trend: Int?) {
    val spot = LocalSpotlight.current
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 14.dp, height = 3.dp).clip(CircleShape).background(spot.text))
        Text("  7-day average", style = SpotType.foot, color = spot.muted, modifier = Modifier.weight(1f))
        if (trend != null) {
            Text(
                when {
                    trend > 0 -> "↑ $trend% vs 4 weeks before"
                    trend < 0 -> "↓ ${-trend}% vs 4 weeks before"
                    else -> "Same as the 4 weeks before"
                },
                style = SpotType.strong, color = spot.text
            )
        }
    }
}
