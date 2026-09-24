package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.ui.components.MiniChart
import com.solarsync.app.ui.components.SyncButton
import com.solarsync.app.viewmodel.HeartRateViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeartRateScreen(
    onBack: () -> Unit,
    viewModel: HeartRateViewModel = hiltViewModel()
) {
    val heartRates by viewModel.heartRates.collectAsState()
    val stats by viewModel.stats.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Heart Rate") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    SyncButton(isSyncing = false, onClick = { viewModel.syncHeartRate() })
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatChip("Avg", "${stats.avg.toInt()}", "BPM", Color(0xFFE53935))
                    StatChip("Max", "${stats.max}", "BPM", Color(0xFFEF5350))
                    StatChip("Min", "${stats.min}", "BPM", Color(0xFFEF9A9A))
                }
            }

            item {
                if (heartRates.size >= 2) {
                    MiniChart(
                        data = heartRates.map { it.bpm.toFloat() },
                        color = Color(0xFFE53935),
                        label = "Today's Heart Rate Trend",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            items(heartRates.take(50)) { rate ->
                HeartRateRow(rate)
            }
        }
    }
}

@Composable
fun StatChip(label: String, value: String, unit: String, color: Color) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = color
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun HeartRateRow(rate: HeartRateEntity) {
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val timeStr = sdf.format(Date(rate.timestamp))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = timeStr,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${rate.bpm} BPM",
                style = MaterialTheme.typography.titleMedium,
                color = if (rate.bpm > 100) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
