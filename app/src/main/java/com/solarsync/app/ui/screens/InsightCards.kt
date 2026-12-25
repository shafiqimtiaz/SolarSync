package com.solarsync.app.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.solarsync.app.ui.components.*
import com.solarsync.app.viewmodel.InsightsUiState

/** Minutes in each heart-rate zone over the last 7 days. */
@Composable
internal fun WeekZonesCard(state: InsightsUiState) {
    val total = state.zones.values.sum()
    ChartCard(title = "Heart-rate zones", trailing = "$total min") {
        if (state.hasZoneHistory) {
            ZoneBars(state.zones, state.maxHr)
        } else {
            Text(
                "No readings this week",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
