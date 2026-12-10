package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.domain.WeekInsight
import com.solarsync.app.domain.formatCount
import com.solarsync.app.ui.components.*
import com.solarsync.app.viewmodel.InsightsUiState
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HIGHLIGHT_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** Minutes in each heart-rate zone over the last 7 days. */
@Composable
internal fun WeekZonesCard(state: InsightsUiState) {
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

/** Goal days, best day, streak and all-time totals for the last 7 days. */
@Composable
internal fun HighlightsCard(state: InsightsUiState, week: WeekInsight) {
    SolarCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(Icons.Rounded.EmojiEvents, size = 32.dp, color = ActiveColor)
            Spacer(Modifier.width(10.dp))
            SectionTitle("Highlights")
        }
        Spacer(Modifier.height(12.dp))
        ValueRow("Goal met", "${week.goalDays} of 7 days")
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        ValueRow(
            primary = "Best day",
            secondary = week.bestDay?.format(HIGHLIGHT_DAY),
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
