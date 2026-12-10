package com.solarsync.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.WatchFaceUploadState
import com.solarsync.app.ble.describe
import com.solarsync.app.domain.nextAlarm
import com.solarsync.app.domain.nextAlarmText
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.ui.theme.SolarAmber
import com.solarsync.app.viewmodel.WatchUiState
import com.solarsync.app.viewmodel.WatchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

const val WATCHFACEBOOK_URL = "http://www.watchfacebook.com/haylou-solar-ls05/"
const val AMAZFIT_FACES_URL = "https://amazfitwatchfaces.com/haylou/fresh?compatible=Solar_LS05"

@Composable
fun WatchScreen(
    onBack: () -> Unit,
    onOpenHealth: () -> Unit,
    viewModel: WatchViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val (name, bytes) = withContext(Dispatchers.IO) { readFile(context, uri) }
                viewModel.chooseWatchFaceFile(name, bytes)
            }
        }
    }
    WatchContent(
        state = state,
        onBack = onBack,
        onOpenHealth = onOpenHealth,
        onSync = viewModel::syncNow,
        onReadWatchFace = viewModel::readWatchFace,
        onChooseFile = { picker.launch(arrayOf("*/*")) },
        onSendFace = viewModel::startWatchFaceUpload,
        onFindFaces = { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No browser found.", Toast.LENGTH_SHORT).show()
            }
        },
        onCancelUpload = viewModel::cancelWatchFaceUpload,
        onConnect = viewModel::connect,
        onDisconnect = viewModel::disconnect,
        onForget = viewModel::forget
    )
}

@Composable
fun WatchContent(
    state: WatchUiState,
    onBack: () -> Unit,
    onOpenHealth: () -> Unit,
    onSync: () -> Unit,
    onReadWatchFace: () -> Unit,
    onChooseFile: () -> Unit,
    onSendFace: (Ls05Protocol.FaceChunkHeader, Boolean, Boolean) -> Unit,
    onFindFaces: (String) -> Unit,
    onCancelUpload: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onForget: () -> Unit,
    modifier: Modifier = Modifier,
    nowProvider: () -> Long = System::currentTimeMillis
) {
    val connected = state.connection is ConnectionState.Connected || state.connection is ConnectionState.ConnectedUnknownProtocol
    val tint = if ((state.battery ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Watch",
            subtitle = state.device?.name ?: "HAYLOU SOLAR LS05",
            accent = BatteryColor,
            onBack = onBack,
            actions = { SyncButton(isSyncing = state.isSyncing, onClick = onSync, compact = true) }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "battery", contentType = "card") {
                HeadlineMetricCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = "Watch charge",
                    value = state.battery?.toString() ?: "--",
                    unit = "%",
                    color = tint,
                    secondary = listOf(
                        "Time left" to (state.timeLeft ?: "--"),
                        "Last reading" to (state.batteryAt?.let { relativeTimeText(nowProvider(), it) } ?: "--")
                    ),
                    extra = {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { ((state.battery ?: 0) / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = tint,
                            trackColor = tint.copy(alpha = 0.18f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }
                )
            }
            item(key = "estimate", contentType = "card") {
                SolarCard(modifier = Modifier.fillMaxWidth()) {
                    val drain = state.drainPerHour
                    Text(
                        if (drain != null) {
                            String.format(Locale.US, "Draining %.1f%% per hour, from the last 14 days of readings.", drain)
                        } else {
                            "The time-left estimate needs at least two battery readings that show a drop."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item(key = "connection", contentType = "card") {
                SettingsCard("Connection") {
                    InfoRow("Status", state.connection.describe())
                    SettingsDivider()
                    InfoRow("Saved watch", state.device?.name ?: state.device?.address ?: "None")
                    SettingsDivider()
                    ActionRow(
                        "Connection health", onClick = onOpenHealth,
                        subtitle = "Android settings that keep SolarSync running"
                    )
                    SettingsDivider()
                    if (connected) {
                        ActionRow("Disconnect", onClick = onDisconnect, showChevron = false)
                    } else {
                        ActionRow("Connect", onClick = onConnect, showChevron = false)
                    }
                }
            }
            item(key = "details", contentType = "card") {
                SettingsCard("Watch details") {
                    InfoRow("Firmware", state.firmware ?: "Not read yet")
                    SettingsDivider()
                    InfoRow(
                        "Last sync",
                        if (state.lastSyncMs > 0) relativeTimeText(nowProvider(), state.lastSyncMs) else "Never"
                    )
                    val next = nextAlarm(state.alarms, Instant.ofEpochMilli(nowProvider()).atZone(ZoneId.systemDefault()).toLocalDateTime())
                    if (next != null) {
                        SettingsDivider()
                        InfoRow("Next alarm", nextAlarmText(next, clockFormat()))
                    }
                }
            }
            item(key = "face", contentType = "card") {
                val face = state.watchFace
                SettingsCard(
                    "Watch face",
                    note = "Use the Haylou app to change the face reliably. Uploading from SolarSync is experimental."
                ) {
                    if (face != null) {
                        InfoRow("Face ID", face.plateId.toString())
                        SettingsDivider()
                        InfoRow("Screen", "${face.width} × ${face.height} px")
                        SettingsDivider()
                        InfoRow("Face type", face.type.toString())
                        SettingsDivider()
                        InfoRow("Largest face file", formatBytes(face.maxSizeBytes))
                    } else {
                        InfoRow("Status", if (connected) "Waiting for the watch" else "Connect to read it")
                    }
                    if (connected) {
                        SettingsDivider()
                        ActionRow("Read again", onClick = onReadWatchFace, showChevron = false)
                    }
                }
            }
            item(key = "upload", contentType = "card") {
                FaceUploadCard(
                    state = state, connected = connected,
                    onChooseFile = onChooseFile, onSend = onSendFace, onFindFaces = onFindFaces, onCancel = onCancelUpload
                )
            }
            if (state.device != null) {
                item(key = "forget", contentType = "card") {
                    SettingsCard("Remove") {
                        ActionRow(
                            "Forget watch", onClick = onForget,
                            subtitle = "Removes the saved watch and its Android registration. On Android 16 and later it also removes the Bluetooth pairing.",
                            titleColor = MaterialTheme.colorScheme.error,
                            showChevron = false
                        )
                    }
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val seconds = (ms + 500) / 1000
    return if (seconds < 90) "About $seconds s" else "About ${(seconds + 30) / 60} min"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bytes"
}

@Composable
private fun FaceUploadCard(
    state: WatchUiState,
    connected: Boolean,
    onChooseFile: () -> Unit,
    onSend: (Ls05Protocol.FaceChunkHeader, Boolean, Boolean) -> Unit,
    onFindFaces: (String) -> Unit,
    onCancel: () -> Unit
) {
    val upload = state.upload
    val chosen = state.chosenFace
    var confirming by remember { mutableStateOf(false) }
    var header by rememberSaveable { mutableStateOf(Ls05Protocol.FaceChunkHeader.INDEX_U16_LENGTH) }
    var sendSize by rememberSaveable { mutableStateOf(false) }
    var slow by rememberSaveable { mutableStateOf(false) }
    val busy = upload is WatchFaceUploadState.Starting || upload is WatchFaceUploadState.Sending ||
        upload is WatchFaceUploadState.Finishing
    val caution = "The upload steps are only partly known, so this may not work. " +
        "If the watch shows a broken face, install a face again with the Haylou app."

    val view = LocalView.current
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }

    if (confirming && chosen != null) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Send ${chosen.name} to the watch?") },
            text = { Text(caution) },
            confirmButton = { TextButton(onClick = { confirming = false; onSend(header, sendSize, slow) }) { Text("Send") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
        )
    }

    SettingsCard(
        "Upload a face (experimental)",
        note = "Sends a face file to the watch exactly as it is. $caution " +
            "The data header used for each chunk is a guess."
    ) {
        if (chosen != null && !busy) {
            InfoRow("File", chosen.name)
            SettingsDivider()
            InfoRow("Size", formatBytes(chosen.sizeBytes))
            SettingsDivider()
            InfoRow("Estimated time", formatDuration(Ls05Protocol.estimateWatchFaceUploadMs(chosen.sizeBytes, state.mtu)))
            if (!chosen.name.endsWith(".bin", ignoreCase = true)) {
                Text(
                    "This is not a .bin file. The watch may reject it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SolarAmber,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            SettingsDivider()
        }
        if (busy) {
            val progress = (upload as? WatchFaceUploadState.Sending)
                ?.let { it.sentChunks / it.totalChunks.toFloat() }
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    when (upload) {
                        is WatchFaceUploadState.Sending -> "Sending chunk ${upload.sentChunks + 1} of ${upload.totalChunks}"
                        is WatchFaceUploadState.Finishing -> "Waiting for the watch to finish"
                        else -> "Waiting for the watch to accept the start"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            if (upload is WatchFaceUploadState.Sending) {
                SettingsDivider()
                ActionRow("Cancel", onClick = onCancel, showChevron = false)
            }
        } else {
            when (upload) {
                is WatchFaceUploadState.Done -> InfoRow("The watch answered", upload.replyHex)
                is WatchFaceUploadState.Failed -> Text(
                    "Not sent. ${upload.reason}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                else -> Unit
            }
            if (upload is WatchFaceUploadState.Done) {
                Text(
                    "Check the watch screen. SolarSync cannot tell what this answer means.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            if (upload is WatchFaceUploadState.Done || upload is WatchFaceUploadState.Failed) SettingsDivider()
            ActionRow(
                "Find faces on Amazfit Watch Faces", onClick = { onFindFaces(AMAZFIT_FACES_URL) },
                subtitle = "amazfitwatchfaces.com, filtered to the Solar LS05"
            )
            SettingsDivider()
            ActionRow(
                "Find faces on WatchFaceBook", onClick = { onFindFaces(WATCHFACEBOOK_URL) },
                subtitle = "watchfacebook.com"
            )
            SettingsDivider()
            ActionRow("Choose file", onClick = onChooseFile, showChevron = false)
            SettingsDivider()
            ActionRow(
                "Chunk header", subtitle = "${header.label}. Tap to try the next layout.",
                onClick = {
                    if (!busy) header = Ls05Protocol.FaceChunkHeader.entries[(header.ordinal + 1) % Ls05Protocol.FaceChunkHeader.entries.size]
                },
                showChevron = false
            )
            SettingsDivider()
            SwitchRow(
                "Send file size with the start", sendSize, { if (!busy) sendSize = it },
                subtitle = "Adds the size after 1A 02"
            )
            SettingsDivider()
            SwitchRow(
                "Send slowly", slow, { if (!busy) slow = it },
                subtitle = "150 ms between pieces instead of 20 ms"
            )
            if (chosen != null) {
                SettingsDivider()
                if (connected) {
                    val sentBefore = upload is WatchFaceUploadState.Done || upload is WatchFaceUploadState.Failed
                    ActionRow(
                        if (sentBefore) "Send again" else "Send to the watch",
                        onClick = { confirming = true }, showChevron = false
                    )
                } else {
                    InfoRow("Status", "Connect to the watch to send")
                }
            }
        }
        if (state.uploadFrames.isNotEmpty()) {
            SettingsDivider()
            Text(
                "Last frames from the watch:\n" + state.uploadFrames.joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }
    }
}

private fun readFile(context: Context, uri: Uri): Pair<String, ByteArray> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "face file"
    val bytes = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
    } catch (e: Exception) {
        ByteArray(0)
    }
    return name to bytes
}
