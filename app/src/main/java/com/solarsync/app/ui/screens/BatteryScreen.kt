package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.ui.components.MiniChart
import com.solarsync.app.ui.components.SyncButton
import com.solarsync.app.viewmodel.BatteryViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryScreen(
    onBack: () -> Unit,
    viewModel: BatteryViewModel = hiltViewModel()
) {
    val batteryHistory by viewModel.batteryHistory.collectAsState()
    val currentBattery by viewModel.currentBattery.collectAsState()
    val drainRate by viewModel.drainRate.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Battery") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    SyncButton(isSyncing = false, onClick = { viewModel.syncBattery() })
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
                            .padding(24.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.BatteryFull,
                            contentDescription = null,
                            tint = Color(0xFFFB8C00),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "${currentBattery ?: "--"}%",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color(0xFFFB8C00)
                            )
                            if (drainRate != null) {
                                Text(
                                    text = "Drain: ${String.format("%.1f", drainRate)}%/hr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                if (batteryHistory.size >= 2) {
                    MiniChart(
                        data = batteryHistory.map { it.percent.toFloat() },
                        color = Color(0xFFFB8C00),
                        label = "Battery Level Today",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            items(batteryHistory.take(50)) { battery ->
                BatteryRow(battery)
            }
        }
    }
}

@Composable
fun BatteryRow(battery: BatteryEntity) {
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val timeStr = sdf.format(Date(battery.timestamp))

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
                text = "${battery.percent}%",
                style = MaterialTheme.typography.titleMedium,
                color = if (battery.percent < 20) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
