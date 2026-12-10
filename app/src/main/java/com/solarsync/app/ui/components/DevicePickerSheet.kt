package com.solarsync.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.solarsync.app.ble.ScannedDevice

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DevicePickerSheet(
    devices: List<ScannedDevice>,
    isScanning: Boolean,
    errorMessage: String?,
    onSelect: (ScannedDevice) -> Unit,
    onRescan: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        DevicePickerContent(devices, isScanning, errorMessage, onSelect, onRescan)
    }
}

@Composable
fun DevicePickerContent(
    devices: List<ScannedDevice>,
    isScanning: Boolean,
    errorMessage: String?,
    onSelect: (ScannedDevice) -> Unit,
    onRescan: () -> Unit
) {
    var showUnnamed by rememberSaveable { mutableStateOf(false) }

    val visible = remember(devices, showUnnamed) {
        devices
            .filter { showUnnamed || !it.name.isNullOrBlank() }
            // Not sorted by signal strength: RSSI changes every second while scanning and rows would jump around.
            .sortedWith(
                compareByDescending<ScannedDevice> { it.isLikelyWatch }
                    .thenByDescending { it.source != ScannedDevice.Source.SCAN }
                    .thenBy { it.name?.lowercase().orEmpty() }
                    .thenBy { it.address }
            )
    }

    Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Choose your watch",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (isScanning) {
                    LoadingIndicator(modifier = Modifier.size(32.dp))
                } else {
                    TextButton(onClick = onRescan) { Text("Scan again") }
                }
            }
            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Show unnamed",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = showUnnamed, onCheckedChange = { showUnnamed = it })
            }
            if (visible.isEmpty() && isScanning) {
                Text(
                    text = "Make sure Bluetooth is on and the watch is nearby. If the watch is connected to another app (Hello Haylou / Haylou Fun), close it first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(visible, key = { it.address }, contentType = { "device" }) { device ->
                    ListItem(
                        headlineContent = { Text(device.name ?: "Unnamed device", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(device.address) },
                        trailingContent = { Text(
                                when (device.source) {
                                    ScannedDevice.Source.CONNECTED -> "Connected to phone"
                                    ScannedDevice.Source.PAIRED -> "Paired"
                                    ScannedDevice.Source.SCAN -> device.rssi?.let { "$it dBm" } ?: ""
                                },
                                style = MaterialTheme.typography.labelMedium
                            ) },
                        colors = ListItemDefaults.colors(
                            containerColor = if (device.isLikelyWatch)
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            else
                                Color.Transparent
                        ),
                        modifier = Modifier.clickable { onSelect(device) }
                    )
                }
            }
        }
    }
}
