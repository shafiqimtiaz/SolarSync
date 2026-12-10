package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.domain.WeekInsight
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.formatCount
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.StepsColor
import com.solarsync.app.viewmodel.InsightsUiState
import com.solarsync.app.viewmodel.InsightsViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun InsightsScreen(
    onBack: () -> Unit,
    viewModel: InsightsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    InsightsContent(state = state, onBack = onBack)
}

private val BEST_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

@Composable
fun InsightsContent(
    state: InsightsUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Insights",
            subtitle = "LAST 7 DAYS",
            accent = MaterialTheme.colorScheme.primary,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val week = state.week
            if (!state.hasData || week == null) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.Insights,
                        color = MaterialTheme.colorScheme.primary,
                        title = "No insights yet",
                        message = "Sync your watch for a few days. Then your steps, heart rate and goals add up here."
                    )
                }
            } else {
                item(key = "steps", contentType = "card") { WeekCard(state, week) }
                if (week.notes.isNotEmpty()) {
                    item(key = "notes", contentType = "card") { NotesCard(week) }
                }
                item(key = "zones", contentType = "card") { ZonesCard(state) }
                item(key = "highlights", contentType = "card") { HighlightsCard(state, week) }
            }
        }
    }
}

@Composable
private fun WeekCard(state: InsightsUiState, week: WeekInsight) {
    HeadlineMetricCard(
        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
        label = "Steps in the last 7 days",
        value = formatCount(week.steps),
        unit = "steps",
        color = StepsColor,
        secondary = listOf(
            "Distance" to "${state.distance} ${state.distanceUnit}",
            "Calories" to "${formatCount(state.calories)} kcal"
        ),
        extra = {
            Spacer(Modifier.height(10.dp))
            Text(
                buildString {
                    append("${week.daysWithData} of 7 days have data")
                    if (week.activeMinutes > 0) append(" · active for ${durationText(week.activeMinutes)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}

@Composable
private fun NotesCard(week: WeekInsight) {
    ChartCard(title = "This week against last week") {
        week.notes.forEach { note ->
            Row(modifier = Modifier.padding(bottom = 8.dp)) {
                Text("• ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun ZonesCard(state: InsightsUiState) {
    val total = state.zones.values.sum()
    ChartCard(title = "Heart-rate zones", trailing = "$total min") {
        if (state.hasZoneHistory) {
            ZoneBars(state.zones, state.maxHr)
        } else {
            Text(
                "No saved heart-rate readings in the last 7 days yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Each saved reading counts as 10 minutes. Your max is ${state.maxHr} bpm (208 − 0.7 × age).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HighlightsCard(state: InsightsUiState, week: WeekInsight) {
    SolarCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(Icons.Rounded.EmojiEvents, HeartColor, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            SectionTitle("Highlights")
        }
        Spacer(Modifier.height(12.dp))
        ValueRow("Goal met", "${week.goalDays} of 7 days")
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        ValueRow(
            primary = "Best day",
            secondary = week.bestDay?.format(BEST_DAY),
            value = "${formatCount(week.bestSteps)} steps"
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        ValueRow(
            primary = "Goal streak",
            secondary = "Days in a row with your step goal",
            value = if (week.streak == 1) "1 day" else "${week.streak} days"
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        ValueRow(
            primary = "All time",
            secondary = if (state.daysTracked == 1) "1 day tracked" else "${state.daysTracked} days tracked",
            value = "${formatCount(state.allTimeSteps)} steps"
        )
        if (week.resting != null) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ValueRow(
                primary = "Resting heart rate",
                secondary = "Average of the last 7 days",
                value = "${week.resting} bpm"
            )
        }
    }
}
