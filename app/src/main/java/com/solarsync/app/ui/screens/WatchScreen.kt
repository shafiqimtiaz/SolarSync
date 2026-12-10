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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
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
import kotlin.math.roundToInt

const val WATCHFACEBOOK_URL = "http://www.watchfacebook.com/haylou-solar-ls05/"
const val AMAZFIT_FACES_URL = "https://amazfitwatchfaces.com/haylou/fresh?compatible=Solar_LS05"

@Composable
fun WatchScreen(
    onOpenHealth: () -> Unit,
    onOpenCamera: () -> Unit = {},
    onOpenAlarms: () -> Unit = {},
    onOpenAutomation: () -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
        onBack = null,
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
        onForget = viewModel::forget,
        onFindWatch = viewModel::findWatch,
        onStopFindWatch = viewModel::stopFindWatch,
        onOpenCamera = onOpenCamera,
        onOpenAlarms = onOpenAlarms,
        onOpenAutomation = onOpenAutomation,
        onOpenBattery = onOpenBattery,
        onOpenSettings = onOpenSettings
    )
}

@Composable
fun WatchContent(
    state: WatchUiState,
    onBack: (() -> Unit)?,
    onOpenHealth: () -> Unit,
    onSync: () -> Unit,
    onReadWatchFace: () -> Unit,
    onChooseFile: () -> Unit,
    onSendFace: () -> Unit,
    onFindFaces: (String) -> Unit,
    onCancelUpload: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onForget: () -> Unit,
    modifier: Modifier = Modifier,
    onFindWatch: () -> Unit = {},
    onStopFindWatch: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenAlarms: () -> Unit = {},
    onOpenAutomation: () -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    nowProvider: () -> Long = System::currentTimeMillis
) {
    val connected = state.connection is ConnectionState.Connected || state.connection is ConnectionState.ConnectedUnknownProtocol
    val tint = if ((state.battery ?: 100) < 20) MaterialTheme.colorScheme.error else BatteryColor
    var faceOpen by rememberSaveable { mutableStateOf(false) }
    var uploadOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Watch",
            subtitle = state.device?.name ?: "Haylou Solar LS05",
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
                        "Charged today" to "+${state.gainedToday}%",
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
                        Spacer(Modifier.height(10.dp))
                        Text(
                            batteryEstimateText(state.timeLeft, state.drainPerHour),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
            item(key = "watch-app", contentType = "card") {
                SettingsCard("Watch and app") {
                    ActionRow("Alarms", onClick = onOpenAlarms, subtitle = "Three alarms on the watch")
                    SettingsDivider()
                    ActionRow("Battery history", onClick = onOpenBattery, subtitle = "Charge level over the last days")
                    SettingsDivider()
                    ActionRow("Automation", onClick = onOpenAutomation, subtitle = "Rules, webhook and macro pad")
                    SettingsDivider()
                    ActionRow("Settings", onClick = onOpenSettings, subtitle = "Profile, watch settings, notifications, data")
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
            if (state.canFindWatch) {
                item(key = "find", contentType = "card") {
                    SettingsCard("Find my watch") {
                        if (state.ringing) {
                            ActionRow("Ringing… Stop", onClick = onStopFindWatch, showChevron = false, titleColor = SolarAmber)
                        } else {
                            ActionRow(
                                "Find watch", onClick = onFindWatch,
                                subtitle = "Makes the watch buzz and ring for up to 30 seconds", showChevron = false
                            )
                        }
                    }
                }
            }
            if (state.canFindWatch) {
                item(key = "camera", contentType = "card") {
                    SettingsCard("Camera remote") {
                        ActionRow(
                            "Open camera", onClick = onOpenCamera,
                            subtitle = "The shutter button on the watch takes a photo while this screen is open",
                            showChevron = false
                        )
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
                    note = "Use the Haylou app to change the face reliably.",
                    expanded = faceOpen,
                    onToggle = { faceOpen = !faceOpen }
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
                    onChooseFile = onChooseFile, onSend = onSendFace, onFindFaces = onFindFaces, onCancel = onCancelUpload,
                    expanded = uploadOpen, onToggle = { uploadOpen = !uploadOpen }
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

/**
 * "About 14 days left, using about 6% a day…". The rate is per day so it matches the days-left figure
 * (0.25%/h rounds to "0.3% per hour", which made 85% look like 12 days).
 */
internal fun batteryEstimateText(timeLeft: String?, drainPerHour: Float?): String {
    if (timeLeft == null || drainPerHour == null) return "The time-left estimate needs at least two battery readings that show a drop."
    val perDay = drainPerHour * 24f
    val rate = if (perDay < 1f) String.format(Locale.US, "%.1f", perDay) else perDay.roundToInt().toString()
    return "$timeLeft, using about $rate% a day over the last 14 days. That is after solar charging."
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FaceUploadCard(
    state: WatchUiState,
    connected: Boolean,
    onChooseFile: () -> Unit,
    onSend: () -> Unit,
    onFindFaces: (String) -> Unit,
    onCancel: () -> Unit,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val upload = state.upload
    val chosen = state.chosenFace
    var confirming by remember { mutableStateOf(false) }
    val busy = upload is WatchFaceUploadState.Starting || upload is WatchFaceUploadState.Sending ||
        upload is WatchFaceUploadState.Finishing
    val caution = "A wrong file can leave the watch showing a broken face. " +
        "If that happens, install a face again with the Haylou app."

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
            confirmButton = { TextButton(onClick = { confirming = false; onSend() }) { Text("Send") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
        )
    }

    // An upload in progress or just finished stays in view even if the card was closed.
    val inProgress = state.upload !is WatchFaceUploadState.Idle
    SettingsCard(
        "Upload a face",
        note = "Sends a face file to the watch exactly as it is. $caution",
        expanded = expanded || inProgress,
        onToggle = if (inProgress) null else onToggle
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
            if (!chosen.looksLikeFace) {
                Text(
                    "This file does not look like an LS05 face (it should start with HSWT).",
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
                        is WatchFaceUploadState.Sending -> "Sending… ${upload.sentChunks + 1} of ${upload.totalChunks} packets"
                        is WatchFaceUploadState.Finishing -> "Waiting for the watch to finish"
                        else -> "Waiting for the watch to accept the start"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                if (progress != null) {
                    LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            if (upload is WatchFaceUploadState.Sending) {
                SettingsDivider()
                ActionRow("Cancel", onClick = onCancel, showChevron = false)
            }
        } else {
            when (upload) {
                is WatchFaceUploadState.Done -> Text(
                    "Watch face installed.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                is WatchFaceUploadState.Failed -> Text(
                    "Not sent. ${upload.reason}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                else -> Unit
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
