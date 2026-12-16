package com.solarsync.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.Wellbeing
import com.solarsync.app.domain.formatCount
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.DashboardViewModel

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
    val wellbeing by viewModel.wellbeing.collectAsStateWithLifecycle()
    HealthContent(
        wellbeing = wellbeing.first,
        weekWellbeing = wellbeing.second,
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
    wellbeing: Wellbeing? = null,
    /** The average score of the 7 days before today. */
    weekWellbeing: Int? = null
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Health", subtitle = "Today")
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (wellbeing != null) {
                item(key = "wellbeing") { WellbeingCard(wellbeing, weekWellbeing) }
            }
            item(key = "heart") {
                val avg = stats?.avgHeartRate?.toInt() ?: 0
                MetricEntry(
                    icon = Icons.Rounded.Favorite,
                    color = HeartColor,
                    title = "Heart rate",
                    value = if (avg > 0) "$avg bpm avg" else "No readings yet",
                    detail = if (restingHeartRate > 0) "Resting $restingHeartRate bpm" else "Trend, zones and resting rate",
                    onClick = onOpenHeart
                )
            }
            item(key = "steps") {
                val steps = stats?.totalSteps ?: 0
                MetricEntry(
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    color = StepsColor,
                    title = "Steps",
                    value = "${formatCount(steps)} of ${formatCount(stepGoal)}",
                    detail = "Hourly, weekly and monthly totals",
                    onClick = onOpenSteps
                )
            }
            item(key = "sleep") {
                MetricEntry(
                    icon = Icons.Rounded.Bedtime,
                    color = SleepColor,
                    title = "Sleep",
                    value = lastNightAsleepMin?.let { "${formatDuration(it)} last night" } ?: "No sleep yet",
                    detail = if (lastNightAsleepMin != null) "Stages and the last 7 nights" else "Wear the watch overnight",
                    onClick = onOpenSleep
                )
            }
            item(key = "workouts") {
                MetricEntry(
                    icon = Icons.Rounded.FitnessCenter,
                    color = ActiveColor,
                    title = "Workouts",
                    value = when (workouts.size) {
                        0 -> "None today"
                        1 -> "1 today"
                        else -> "${workouts.size} today"
                    },
                    detail = "Sport sessions from the watch and their heart rate",
                    onClick = onOpenWorkouts
                )
            }
        }
    }
}

@Composable
private fun MetricEntry(
    icon: ImageVector,
    color: Color,
    title: String,
    value: String,
    detail: String,
    onClick: () -> Unit
) {
    SolarCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(icon, size = 44.dp, color = color)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Sleep, steps and resting heart rate as one score out of 100, with the part each adds. */
@Composable
private fun WellbeingCard(w: Wellbeing, week: Int?) {
    val spot = LocalSpotlight.current
    SpotCard(
        "Well-being",
        Modifier.fillMaxWidth(),
        trailing = week?.let { { Text("7-day avg $it", style = SpotType.foot, color = spot.muted) } }
    ) {
        SpotValue("${w.score}", "/ 100", style = SpotType.big)
        Spacer(Modifier.height(12.dp))
        listOf(
            Triple("Sleep", w.sleep, SleepColor),
            Triple("Steps", w.steps, StepsColor),
            Triple("Resting heart", w.heart, HeartColor)
        ).forEach { (label, part, color) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = SpotType.label, color = spot.muted, modifier = Modifier.width(104.dp), maxLines = 1)
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(spot.tile)) {
                    if (part != null) Box(Modifier.fillMaxWidth(part / 100f).fillMaxHeight().clip(CircleShape).background(color))
                }
                Text(
                    part?.toString() ?: "–",
                    style = SpotType.strong,
                    color = spot.text,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(36.dp)
                )
            }
        }
    }
}
