package com.solarsync.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.Wellbeing
import com.solarsync.app.domain.compactDuration
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.lineChartDescription
import com.solarsync.app.domain.wellbeingReason
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.viewmodel.DashboardViewModel
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** The Health tab: one entry per metric, each showing today's number and opening its own screen. */
@Composable
fun HealthScreen(
    onOpenHeart: () -> Unit,
    onOpenSteps: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenWorkouts: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val stats by viewModel.todayStats.collectAsStateWithLifecycle()
    val summary by viewModel.todaySummary.collectAsStateWithLifecycle()
    val goal by viewModel.stepGoal.collectAsStateWithLifecycle()
    val asleep by viewModel.lastNightAsleepMin.collectAsStateWithLifecycle()
    val workouts by viewModel.todayWorkouts.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val wellbeing by viewModel.wellbeing.collectAsStateWithLifecycle()
    HealthContent(
        wellbeing = wellbeing,
        today = today,
        stats = stats,
        restingHeartRate = summary?.restingHeartRate ?: 0,
        stepGoal = goal,
        lastNightAsleepMin = asleep,
        workouts = workouts,
        onOpenHeart = onOpenHeart,
        onOpenSteps = onOpenSteps,
        onOpenSleep = onOpenSleep,
        onOpenWorkouts = onOpenWorkouts
    )
}

@Composable
fun HealthContent(
    stats: TodayStats?,
    restingHeartRate: Int,
    stepGoal: Int,
    lastNightAsleepMin: Int?,
    workouts: List<WorkoutEntity>,
    onOpenHeart: () -> Unit,
    onOpenSteps: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenWorkouts: () -> Unit,
    modifier: Modifier = Modifier,
    /** The last 7 days that have a score, oldest first; null while loading. */
    wellbeing: List<Pair<LocalDate, Wellbeing>>? = null,
    today: LocalDate = LocalDate.now()
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Health")
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            if (wellbeing != null) {
                item(key = "wellbeing") { WellbeingHero(wellbeing, today) }
            }
            item(key = "metrics") {
                val spot = LocalSpotlight.current
                val avg = stats?.avgHeartRate?.toInt() ?: 0
                val bpm = if (restingHeartRate > 0) restingHeartRate else avg
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val half = Modifier.weight(1f).fillMaxHeight()
                        MetricTile(
                            "Heart", Icons.Rounded.Favorite,
                            value = if (bpm > 0) "$bpm" else "No data",
                            unit = if (bpm > 0) "bpm" else null,
                            sub = when {
                                restingHeartRate > 0 -> "Resting"
                                avg > 0 -> "Average"
                                else -> null
                            },
                            container = spot.heartCard, tint = HeartColor, onClick = onOpenHeart, modifier = half
                        )
                        MetricTile(
                            "Steps", Icons.AutoMirrored.Rounded.DirectionsWalk,
                            value = formatCount(stats?.totalSteps ?: 0),
                            sub = "of ${formatCount(stepGoal)}",
                            onClick = onOpenSteps, modifier = half
                        )
                    }
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val half = Modifier.weight(1f).fillMaxHeight()
                        MetricTile(
                            "Sleep", Icons.Rounded.Bedtime,
                            value = lastNightAsleepMin?.let(::compactDuration) ?: "No data",
                            sub = lastNightAsleepMin?.let { "Last night" },
                            container = spot.sleepCard, tint = SleepColor, onClick = onOpenSleep, modifier = half
                        )
                        MetricTile(
                            "Workouts", Icons.Rounded.FitnessCenter,
                            value = "${workouts.size}",
                            sub = "Today",
                            container = spot.activeCard, tint = ActiveColor, onClick = onOpenWorkouts, modifier = half
                        )
                    }
                }
            }
        }
    }
}

/** Sleep, steps and resting heart rate as one score out of 100: the dial, what moved it, its parts and the last 7 days. */
@Composable
private fun WellbeingHero(week: List<Pair<LocalDate, Wellbeing>>, today: LocalDate) {
    val spot = LocalSpotlight.current
    val now = week.lastOrNull()?.takeIf { it.first == today }?.second
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gauge(
            progress = (now?.score ?: 0) / 100f,
            // The black track of a filled dial is too heavy when there is nothing on it.
            track = if (now == null) spot.tile else spot.navBar,
            description = now?.let { "Well-being ${it.score} of 100" } ?: "No well-being score yet",
            modifier = Modifier.width(264.dp)
        ) {
            Column(Modifier.padding(horizontal = 36.dp).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                if (now != null) {
                    FitText("${countUp(now.score)}", style = SpotType.display, color = spot.text)
                }
                Text("Well-being", style = SpotType.label.copy(fontSize = 16.sp), color = spot.muted, maxLines = 1)
            }
        }
        Text(
            now?.let(::wellbeingReason) ?: "Wear your watch to score",
            style = SpotType.headline.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = spot.text,
            textAlign = TextAlign.Center
        )
        if (now != null) {
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Sleep" to now.sleep, "Steps" to now.steps, "Resting HR" to now.heart).forEach { (label, part) ->
                    ScorePart(label, part, Modifier.weight(1f))
                }
            }
        }
        if (week.size >= 2) {
            val scores = remember(week) { week.map { it.second.score.toFloat() } }
            Sparkline(
                scores, spot.accentInk,
                Modifier.padding(top = 28.dp).fillMaxWidth().height(64.dp).semantics {
                    contentDescription = lineChartDescription("Well-being, last 7 days", scores, "of 100")
                }
            )
            // A day without a score has no point on the line, so it gets no letter either.
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEach { (day, _) ->
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = SpotType.foot,
                        color = if (day == today) spot.text else spot.muted
                    )
                }
            }
        }
    }
}

/** One part of the score: its value over a short bar. A part without data has an empty bar. */
@Composable
private fun ScorePart(label: String, part: Int?, modifier: Modifier = Modifier) {
    val spot = LocalSpotlight.current
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(part?.toString() ?: "None", style = SpotType.value, color = if (part == null) spot.muted else spot.text, maxLines = 1)
        Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(spot.navBar)) {
            Box(Modifier.fillMaxWidth((part ?: 0) / 100f).fillMaxHeight().clip(CircleShape).background(spot.navAccent))
        }
        Text(label, style = SpotType.foot, color = spot.muted)
    }
}
