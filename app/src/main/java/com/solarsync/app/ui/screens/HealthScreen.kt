package com.solarsync.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.Wellbeing
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.lineChartDescription
import com.solarsync.app.domain.wellbeingReason
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.ui.theme.StepsColor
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
        ScreenHeader(title = "Health", subtitle = "Today")
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (wellbeing != null) {
                item(key = "wellbeing") { WellbeingHero(wellbeing, today) }
            }
            item(key = "metrics") {
                val avg = stats?.avgHeartRate?.toInt() ?: 0
                SolarCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 6.dp)) {
                    MetricRow(
                        Icons.Rounded.Favorite, HeartColor, "Heart rate",
                        when {
                            restingHeartRate > 0 -> "Resting $restingHeartRate bpm"
                            avg > 0 -> "$avg bpm avg"
                            else -> "No readings yet"
                        },
                        onOpenHeart
                    )
                    MetricRow(
                        Icons.AutoMirrored.Rounded.DirectionsWalk, StepsColor, "Steps",
                        "${formatCount(stats?.totalSteps ?: 0)} of ${formatCount(stepGoal)}", onOpenSteps
                    )
                    MetricRow(
                        Icons.Rounded.Bedtime, SleepColor, "Sleep",
                        lastNightAsleepMin?.let { "${formatDuration(it)} last night" } ?: "No sleep yet", onOpenSleep
                    )
                    MetricRow(
                        Icons.Rounded.FitnessCenter, ActiveColor, "Workouts",
                        if (workouts.isEmpty()) "None today" else "${workouts.size} today", onOpenWorkouts
                    )
                }
            }
        }
    }
}

/** The way into a metric's own screen, with today's number. */
@Composable
private fun MetricRow(icon: ImageVector, color: Color, title: String, value: String, onClick: () -> Unit) {
    val spot = LocalSpotlight.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open ${title.lowercase()}", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconChip(icon, size = 40.dp, color = color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SpotType.strong.copy(fontSize = 15.sp), color = spot.text)
            Text(value, style = SpotType.label, color = spot.muted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = spot.muted)
    }
}

/** Sleep, steps and resting heart rate as one score out of 100: what moved it, its parts and the last 7 days. */
@Composable
private fun WellbeingHero(week: List<Pair<LocalDate, Wellbeing>>, today: LocalDate) {
    val spot = LocalSpotlight.current
    val now = week.lastOrNull()?.takeIf { it.first == today }?.second
    SpotHero(
        label = "Well-being",
        value = now?.score?.toString() ?: "--",
        unit = "/ 100",
        sub = now?.let(::wellbeingReason) ?: "Needs sleep, steps or resting heart rate"
    ) {
        if (now != null) {
            HeroFigures(
                listOf("Sleep" to now.sleep, "Steps" to now.steps, "Resting HR" to now.heart)
                    .map { (label, part) -> label to (part?.toString() ?: "--") }
            )
        }
        if (week.size >= 2) {
            val scores = remember(week) { week.map { it.second.score.toFloat() } }
            Sparkline(
                scores, spot.onAccent,
                Modifier.padding(top = 18.dp).fillMaxWidth().height(56.dp).semantics {
                    contentDescription = lineChartDescription("Well-being, last 7 days", scores, "of 100")
                }
            )
            // A day without a score has no point on the line, so it gets no letter either.
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEach { (day, _) ->
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = SpotType.foot,
                        color = if (day == today) spot.onAccent else spot.onAccentSoft
                    )
                }
            }
        }
    }
}
