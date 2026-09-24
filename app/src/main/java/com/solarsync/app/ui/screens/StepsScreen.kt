package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.ui.components.MiniChart
import com.solarsync.app.ui.components.SyncButton
import com.solarsync.app.viewmodel.StepsViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepsScreen(
    onBack: () -> Unit,
    viewModel: StepsViewModel = hiltViewModel()
) {
    val steps by viewModel.steps.collectAsState()
    val stats by viewModel.stats.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Steps") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    SyncButton(isSyncing = false, onClick = { viewModel.syncSteps() })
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
                    StatChip("Total", "${stats.total}", "", Color(0xFF43A047))
                    StatChip("Run", "${stats.runSteps}", "", Color(0xFF66BB6A))
                    StatChip("Walk", "${stats.walkSteps}", "", Color(0xFF81C784))
                }
            }

            item {
                if (steps.size >= 2) {
                    MiniChart(
                        data = steps.map { it.steps.toFloat() },
                        color = Color(0xFF43A047),
                        label = "Steps Per Hour",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            items(steps.take(50)) { step ->
                StepRow(step)
            }
        }
    }
}

@Composable
fun StepRow(step: StepEntity) {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    val timeStr = sdf.format(Date(step.timestamp))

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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (step.runSteps > 0 || step.walkSteps > 0) {
                    Text(
                        text = "Run: ${step.runSteps} / Walk: ${step.walkSteps}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "${step.steps} steps",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
