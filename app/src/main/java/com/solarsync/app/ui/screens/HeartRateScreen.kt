package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.viewmodel.HeartRateViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HeartRateScreen(
    onBack: (() -> Unit)? = null,
    viewModel: HeartRateViewModel = hiltViewModel()
) {
    val heartRates by viewModel.heartRates.collectAsState()
    val stats by viewModel.stats.collectAsState()

    HeartRateContent(
        heartRates = heartRates,
        stats = stats,
        onBack = onBack,
        onSyncClick = { viewModel.syncHeartRate() }
    )
}

private val TIME_SECONDS = DateTimeFormatter.ofPattern("HH:mm:ss")
private val TIME_SHORT = DateTimeFormatter.ofPattern("HH:mm")

internal fun formatTime(millis: Long, formatter: DateTimeFormatter = TIME_SECONDS): String =
    formatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
fun HeartRateContent(
    heartRates: List<HeartRateEntity>,
    stats: HeartRateViewModel.HrStats,
    onBack: (() -> Unit)?,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Heart rate",
            subtitle = "TODAY",
            accent = HeartColor,
            onBack = onBack,
            actions = { SyncButton(isSyncing = false, onClick = onSyncClick, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (heartRates.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.MonitorHeart,
                        color = HeartColor,
                        title = "No heart-rate data yet",
                        message = "Sync your watch to pull today's readings.",
                        actionLabel = "Sync now",
                        onAction = onSyncClick
                    )
                }
            } else {
                val ordered = heartRates.sortedBy { it.timestamp }
                item {
                    HeadlineMetricCard(
                        icon = Icons.Rounded.Favorite,
                        label = "Average today",
                        value = "${stats.avg.toInt()}",
                        unit = "bpm",
                        color = HeartColor,
                        secondary = listOf("Max" to "${stats.max} bpm", "Min" to "${stats.min} bpm")
                    )
                }
                if (ordered.size >= 2) {
                    item {
                        ChartCard(title = "Trend", trailing = "${ordered.size} readings") {
                            LineAreaChart(
                                data = ordered.map { it.bpm.toFloat() },
                                color = HeartColor,
                                xLabels = listOf(
                                    formatTime(ordered.first().timestamp, TIME_SHORT),
                                    formatTime(ordered[ordered.size / 2].timestamp, TIME_SHORT),
                                    formatTime(ordered.last().timestamp, TIME_SHORT)
                                )
                            )
                        }
                    }
                }
                item {
                    ListCard(title = "Recent readings", items = heartRates.take(50)) { rate ->
                        ValueRow(
                            primary = formatTime(rate.timestamp),
                            value = "${rate.bpm} bpm",
                            valueColor = if (rate.bpm > 100) HeartColor else androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
