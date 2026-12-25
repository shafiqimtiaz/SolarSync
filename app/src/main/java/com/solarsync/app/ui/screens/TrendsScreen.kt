package com.solarsync.app.ui.screens

import com.solarsync.app.domain.weekdayRhythm
import com.solarsync.app.domain.stepsTrendPercent
import com.solarsync.app.domain.rollingAverage
import com.solarsync.app.domain.activityHeatmap
import com.solarsync.app.data.entity.StepEntity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.solarsync.app.ui.theme.sleepStage
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.domain.*
import com.solarsync.app.repository.SensorRepository.AllTimeStats
import com.solarsync.app.ui.components.*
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
    val sleepGoal by viewModel.sleepGoalMin.collectAsStateWithLifecycle()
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
        sleepGoalMin = sleepGoal,
        onMonthChange = viewModel::setMonth,
        onDayClick = onNavigateToDay,
        onBack = onBack,
        today = today,
        insights = insights
    )
}

private const val CHART_DAYS = 14

enum class TrendsTab(val label: String) { WEEK("Week"), PATTERNS("Patterns"), ALL("All time") }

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
    hourly: List<StepEntity> = emptyList(),
    sleepGoalMin: Int = SLEEP_GOAL_MIN,
    initialTab: TrendsTab = TrendsTab.WEEK
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val sorted = remember(dailySummaries) { dailySummaries.sortedBy { it.date } }
    val recent = remember(sorted) { sorted.takeLast(CHART_DAYS) }
    val average = remember(sorted) { rollingAverage(sorted.map { it.totalSteps.toFloat() }).takeLast(CHART_DAYS) }
    val heatmap = remember(hourly, today) { activityHeatmap(hourly, today) }
    val stepsByDate = remember(dailySummaries) {
        dailySummaries.mapNotNull { s -> s.date.toLocalDateOrNull()?.let { it to s.totalSteps } }.toMap()
    }
    val rhythm = remember(stepsByDate, nights, today) { weekdayRhythm(stepsByDate, nights, today) }
    val trend = remember(stepsByDate, today) { stepsTrendPercent(stepsByDate, today) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Trends", onBack = onBack)
        if (dailySummaries.isEmpty()) {
            EmptyTrends()
            return@Column
        }
        SegmentedToggle(
            options = TrendsTab.entries.map { it to it.label },
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = ScreenGutter)
        )
        // A list per tab, so each one opens at its top.
        key(tab) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (tab) {
                    TrendsTab.WEEK -> {
                        item(key = "steps", contentType = "hero") { WeekHero(stepsByDate, today, goal) }
                        item(key = "figures", contentType = "tiles") { WeekFigures(dailySummaries, stepsByDate, today, goal) }
                        item(key = "sleep", contentType = "card") { WeekSleep(nights, today, sleepGoalMin) }
                        item(key = "off-pattern", contentType = "card") { OffPatternCard(stepsByDate, nights, today, onDayClick) }
                        if (insights.hasData && insights.week != null) {
                            item(key = "zones", contentType = "card") { WeekZonesCard(insights) }
                        }
                    }
                    TrendsTab.PATTERNS -> {
                        item(key = "move", contentType = "hero") {
                            if (heatmap != null) {
                                ActivityHeatmapHero(heatmap)
                            } else {
                                Text("Movement map needs hourly steps", style = SpotType.label, color = LocalSpotlight.current.muted)
                            }
                        }
                        if (rhythm.count { it.steps != null } >= 3) {
                            item(key = "rhythm", contentType = "card") { WeekdayRhythmCard(rhythm) }
                        }
                        item(key = "month", contentType = "card") {
                            MonthCard(month, dailySummaries, goal, today, onMonthChange, onDayClick)
                        }
                        if (recent.size >= 2) {
                            item(key = "chart", contentType = "card") {
                                val values = remember(recent) { recent.map { it.totalSteps.toFloat() } }
                                ChartCard(title = "Steps per day") {
                                    BarChart(
                                        values = values,
                                        labels = remember(recent) { recent.map { dayLabel(it.date) } },
                                        color = LocalSpotlight.current.selected,
                                        labelEvery = 2,
                                        goal = goal.toFloat(),
                                        lineValues = average,
                                        lineColor = LocalSpotlight.current.text,
                                        description = barChartDescription("Steps per day, last ${recent.size} days", values, "steps", goal.toFloat())
                                    )
                                    StepsTrendLegend(trend)
                                }
                            }
                        }
                    }
                    TrendsTab.ALL -> {
                        item(key = "all-time", contentType = "hero") { AllTimeHero(dailySummaries, allTimeStats) }
                        listCardItems(
                            title = "Days",
                            items = dailySummaries,
                            key = { it.date },
                            rowContentType = "day"
                        ) { summary ->
                            ValueRow(
                                primary = longDate(summary.date),
                                secondary = "${summary.avgHeartRate.toInt()} bpm · ${summary.activeMinutes} active min",
                                value = "${formatCount(summary.totalSteps)} steps",
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable(onClickLabel = "Open day") {
                                        summary.date.toLocalDateOrNull()?.let(onDayClick)
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** No days yet: an outline of the week chart, what is missing and what to do. */
@Composable
private fun EmptyTrends() {
    val spot = LocalSpotlight.current
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenGutter, vertical = 48.dp)) {
        WeekColumns(
            now = List(7) { 0 },
            before = listOf(5, 7, 4, 8, 6, 10, 7),
            modifier = Modifier.fillMaxWidth().height(180.dp)
        )
        Spacer(Modifier.height(32.dp))
        Text("No history yet", style = SpotType.headline, color = spot.text, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        Text("Sync your watch to start.", style = SpotType.label, color = spot.muted)
    }
}

@Composable
private fun AllTimeHero(summaries: List<DailySummaryEntity>, stats: AllTimeStats) {
    val best = remember(summaries) { summaries.maxBy { it.totalSteps } }
    val average = remember(summaries) { summaries.map { it.totalSteps }.average().toInt() }
    val bestDate = best.date.toLocalDateOrNull()?.format(STORY_DATE) ?: best.date
    SpotHero(
        label = "All-time steps",
        value = formatCount(stats.totalSteps),
        chip = if (stats.daysTracked == 1) "1 day" else "${stats.daysTracked} days"
    ) {
        HeroFigures(listOf("Best, $bestDate" to formatCount(best.totalSteps), "Daily average" to formatCount(average)))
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
            s.date.toLocalDateOrNull()?.let { it to goalProgress(s.totalSteps, goal) }
        }.toMap()
    }
    val earliest = remember(summaries) {
        summaries.mapNotNull { it.date.toLocalDateOrNull() }.minOrNull()?.let { YearMonth.from(it) }
    }
    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp)) {
        StepperHeader(
            title = monthTitle(month),
            onPrevious = if (earliest != null && month.isAfter(earliest)) ({ onMonthChange(month.minusMonths(1)) }) else null,
            onNext = if (month.isBefore(YearMonth.from(today))) ({ onMonthChange(month.plusMonths(1)) }) else null
        )
        Spacer(Modifier.height(8.dp))
        MonthGrid(month = month, progressByDate = progress, today = today, onDayClick = onDayClick)
    }
}

private fun dayLabel(date: String): String = date.toLocalDateOrNull()?.dayOfMonth?.toString() ?: date.takeLast(2)

private fun longDate(date: String): String =
    date.toLocalDateOrNull()?.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)) ?: date

/** The week's steps as the screen's one big figure, its change, and the days against the week before. */
@Composable
private fun WeekHero(steps: Map<LocalDate, Int>, today: LocalDate, goal: Int) {
    val spot = LocalSpotlight.current
    val days = remember(today) { (6L downTo 0L).map { today.minusDays(it) } }
    val now = days.map { steps[it] ?: 0 }
    val before = days.map { steps[it.minusDays(7)] ?: 0 }
    val total = now.sum()
    val change = if (before.sum() > 0) ((total - before.sum()) * 100.0 / before.sum()).roundToInt() else null
    val range = "${days.first().format(STORY_DATE)} – ${today.format(STORY_DATE)}"
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) "Sunday recap, $range" else range,
            style = SpotType.label, color = spot.muted
        )
        FitText(formatCount(total), style = SpotType.display.copy(fontSize = 80.sp, lineHeight = 88.sp), color = spot.text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("steps", style = SpotType.strong.copy(fontSize = 18.sp), color = spot.muted)
            if (change != null) {
                Spacer(Modifier.width(12.dp))
                val spoken = when {
                    change > 0 -> "$change% more than the week before"
                    change < 0 -> "${-change}% fewer than the week before"
                    else -> "Same as the week before"
                }
                Text(
                    if (change == 0) "Same" else "${if (change > 0) "↑" else "↓"} ${abs(change)}%",
                    style = SpotType.strong,
                    color = spot.text,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(spot.tile)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = spoken }
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        val description = "Steps by day, this week against the week before, goal ${formatCount(goal)}. " +
            days.indices.joinToString("; ") {
                "${days[it].format(WEEKDAY)}: ${formatCount(now[it])}, week before ${formatCount(before[it])}"
            }
        WeekColumns(
            now = now,
            before = before,
            modifier = Modifier.fillMaxWidth().height(184.dp).semantics { contentDescription = description },
            labels = days.map { it.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
            goal = goal
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Key("This week") { drawCircle(spot.selected) }
            Key("Week before") { drawCircle(spot.muted, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx())) }
            Key("Goal") { drawLine(spot.muted, Offset(0f, center.y), Offset(size.width, center.y), 1.5.dp.toPx(), pathEffect = dashes()) }
        }
    }
}

@Composable
private fun Key(label: String, mark: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp), onDraw = mark)
        Spacer(Modifier.width(6.dp))
        Text(label, style = SpotType.foot, color = LocalSpotlight.current.muted)
    }
}

private fun DrawScope.dashes() = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))

/** Paired columns a day: this week filled in the accent, the same weekday the week before as an outline. */
@Composable
private fun WeekColumns(
    now: List<Int>,
    before: List<Int>,
    modifier: Modifier = Modifier,
    labels: List<String> = emptyList(),
    goal: Int = 0
) {
    val spot = LocalSpotlight.current
    val measurer = rememberTextMeasurer()
    val tick = SpotType.foot.copy(color = spot.muted)
    val strong = SpotType.strong.copy(fontSize = 12.sp, color = spot.text)
    Canvas(modifier) {
        val labelH = if (labels.isEmpty()) 0f else measurer.measure("M", strong).size.height + 8.dp.toPx()
        val peakH = measurer.measure("0", strong).size.height + 4.dp.toPx()
        val bottom = size.height - labelH
        val max = maxOf(goal, now.max(), before.max(), 1).toFloat()
        fun heightOf(v: Int) = (bottom - peakH) * v / max
        val slot = size.width / now.size
        val gap = 4.dp.toPx()
        val barW = ((slot - gap) * 0.4f).coerceAtMost(16.dp.toPx())
        val radius = CornerRadius(barW / 2)
        val line = 1.5.dp.toPx()
        if (goal > 0) {
            val y = bottom - heightOf(goal)
            drawLine(spot.muted, Offset(0f, y), Offset(size.width, y), line, pathEffect = dashes())
        }
        val best = if (now.max() > 0) now.indexOf(now.max()) else -1
        now.indices.forEach { i ->
            val cx = slot * i + slot / 2
            if (before[i] > 0) {
                val h = heightOf(before[i]).coerceAtLeast(barW)
                drawRoundRect(
                    spot.muted, Offset(cx - gap / 2 - barW + line / 2, bottom - h + line / 2),
                    Size(barW - line, h - line), radius, style = Stroke(line)
                )
            }
            if (now[i] > 0) {
                val h = heightOf(now[i]).coerceAtLeast(barW)
                drawRoundRect(spot.selected, Offset(cx + gap / 2, bottom - h), Size(barW, h), radius)
            }
            if (i == best) {
                val value = measurer.measure(formatCount(now[i]), strong)
                val x = (cx + gap / 2 + barW / 2 - value.size.width / 2f).coerceIn(0f, size.width - value.size.width)
                drawText(value, topLeft = Offset(x, bottom - heightOf(now[i]) - peakH))
            }
            labels.getOrNull(i)?.let {
                val text = measurer.measure(it, if (i == now.lastIndex) strong else tick)
                drawText(text, topLeft = Offset(cx - text.size.width / 2f, bottom + 8.dp.toPx()))
            }
        }
    }
}

/** "↑ 12 min" against the week before; null when either week has no value. */
private fun delta(now: Int?, before: Int?, unit: String): String? = when {
    now == null || before == null -> null
    now == before -> "No change"
    else -> "${if (now > before) "↑" else "↓"} ${formatCount(abs(now - before))} $unit"
}

/** Goal days, streak, active time and resting heart rate as four tiles. */
@Composable
private fun WeekFigures(summaries: List<DailySummaryEntity>, steps: Map<LocalDate, Int>, today: LocalDate, goal: Int) {
    val spot = LocalSpotlight.current
    val (now, before) = remember(summaries, today) { compareWeeks(summaries, today) }
    val goalDays = remember(steps, today, goal) { periodStats(steps, today.minusDays(6), today, goal).daysGoalMet }
    val met = (6L downTo 0L).map { (steps[today.minusDays(it)] ?: 0) >= goal }
    val streak = remember(steps, today, goal) { goalStreak(steps, goal, today) }
    val tiles: List<@Composable (Modifier) -> Unit> = listOf(
        {
            MetricTile("Goal days", Icons.Rounded.Flag, "$goalDays/7", it) {
                // One dot a day, oldest first.
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    val d = size.height
                    met.forEachIndexed { i, done ->
                        drawCircle(if (done) spot.selected else spot.tile, d / 2, Offset(d / 2 + i * d * 1.6f, d / 2))
                    }
                }
            }
        },
        { MetricTile("Streak", Icons.Rounded.Bolt, "$streak", it, unit = if (streak == 1) "day" else "days") },
        {
            MetricTile(
                "Active", Icons.Rounded.LocalFireDepartment, formatCount(now.activeMinutes), it, unit = "min",
                container = spot.activeCard, tint = spot.active,
                sub = delta(now.activeMinutes, before.activeMinutes.takeIf { before.daysWithData > 0 }, "min")
            )
        },
        {
            MetricTile(
                "Resting", Icons.Rounded.Favorite, now.avgResting?.toString() ?: "None", it,
                unit = now.avgResting?.let { "bpm" }, container = spot.heartCard, tint = spot.heart,
                sub = delta(now.avgResting, before.avgResting, "bpm")
            )
        }
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile -> tile(Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/** The week's sleep in three figures: average night, debt against the goal and how much bedtimes move. */
@Composable
private fun WeekSleep(nights: List<SleepNight>, today: LocalDate, goalMin: Int) {
    val spot = LocalSpotlight.current
    val debt = remember(nights, today, goalMin) { sleepDebt(nights, today, goalMin) }
    val average = remember(nights, today) {
        nightsByDate(nights).filterKeys { it > today.minusDays(7) && it <= today }.values
            .map { it.asleepMin }.average()
    }
    val drift = remember(nights, today, goalMin) { bodyClock(nights, today, goalMin, days = 7)?.driftMin }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SpotRadius)).background(spot.sleepCard).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = spot.sleepStage(SleepStage.LIGHT), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sleep", style = SpotType.label, color = spot.muted)
        }
        Spacer(Modifier.height(10.dp))
        if (debt.nights == 0) {
            Text("No sleep this week", style = SpotType.label, color = spot.text)
            return@Column
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SleepFigure("Average", shortDuration(average.roundToInt()))
            SleepFigure("Debt", if (debt.debtMin == 0) "None" else shortDuration(debt.debtMin))
            if (drift != null) SleepFigure("Bedtime", "±${shortDuration(drift)}")
        }
    }
}

@Composable
private fun SleepFigure(label: String, value: String) {
    val spot = LocalSpotlight.current
    Column(Modifier.padding(end = 8.dp).semantics(mergeDescendants = true) {}) {
        Text(value, style = SpotType.value.copy(fontSize = 24.sp, lineHeight = 30.sp), color = spot.text, maxLines = 1)
        Text(label, style = SpotType.foot, color = spot.muted)
    }
}

private val STORY_DATE = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())

/** The domain's sentence about an unusual day, cut to its figure and direction. */
private fun shortReason(reason: String): String {
    val arrow = when {
        "below" in reason || "under" in reason -> " ↓"
        "above" in reason || "over" in reason -> " ↑"
        else -> ""
    }
    return reason.substringBefore(", ").removeSuffix(" than usual").replaceFirstChar { it.uppercase() } + arrow
}

/** Recent days that were far from the usual: few or many steps, a short night, a late bedtime. */
@Composable
private fun OffPatternCard(steps: Map<LocalDate, Int>, nights: List<SleepNight>, today: LocalDate, onDayClick: (LocalDate) -> Unit) {
    val spot = LocalSpotlight.current
    val days = remember(steps, nights, today) { offPatternDays(steps, nights, today) }
    SettingsCard("Off-pattern days") {
        if (days.isEmpty()) {
            Text("Nothing unusual", style = SpotType.label, color = spot.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
        }
        days.forEachIndexed { i, day ->
            if (i > 0) SettingsDivider()
            val name = day.date.format(WEEKDAY)
            val spoken = "$name ${day.date.format(STORY_DATE)}. ${day.reasons.joinToString(". ")}"
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Open day") { onDayClick(day.date) }
                    .semantics { contentDescription = spoken }
                    .heightIn(min = 56.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(spot.tile), contentAlignment = Alignment.Center) {
                    Text(day.date.dayOfMonth.toString(), style = SpotType.strong.copy(fontSize = 16.sp), color = spot.text, modifier = Modifier.clearAndSetSemantics {})
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                    Text(name, style = SpotType.strong.copy(fontSize = 15.sp), color = spot.text)
                    day.reasons.forEach { Text(shortReason(it), style = SpotType.foot, color = spot.muted) }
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
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Key("7-day average") { drawLine(spot.text, Offset(0f, center.y), Offset(size.width, center.y), 3.dp.toPx()) }
        if (trend != null) {
            Text(
                when {
                    trend > 0 -> "↑ $trend% vs 4 weeks"
                    trend < 0 -> "↓ ${-trend}% vs 4 weeks"
                    else -> "Same as 4 weeks"
                },
                style = SpotType.strong, color = spot.text
            )
        }
    }
}
