package com.solarsync.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.WatchFaceUploadState
import com.solarsync.app.ble.WatchFaceFiles
import com.solarsync.app.ble.describe
import com.solarsync.app.domain.nextAlarm
import com.solarsync.app.domain.nextAlarmText
import com.solarsync.app.domain.relativeTimeText
import com.solarsync.app.service.CameraShutterService
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.SpotlightPalette
import com.solarsync.app.ui.theme.WarnColor
import com.solarsync.app.ui.theme.bestOn
import com.solarsync.app.viewmodel.WatchUiState
import com.solarsync.app.viewmodel.WatchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val WATCHFACEBOOK_URL = "http://www.watchfacebook.com/haylou-solar-ls05/"
const val AMAZFIT_FACES_URL = "https://amazfitwatchfaces.com/haylou/fresh?compatible=Solar_LS05"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchScreen(
    onOpenHealth: () -> Unit,
    onOpenAutomation: () -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    viewModel: WatchViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shutter by CameraShutterService.running.collectAsStateWithLifecycle()
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    if (setupOpen && shutter == null) {
        ModalBottomSheet(
            onDismissRequest = { setupOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CameraShutterSetup(
                restricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                onTurnOn = { context.open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "Accessibility settings not found.") },
                onAppInfo = {
                    val app = Uri.fromParts("package", context.packageName, null)
                    context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app), "App info not found.")
                },
                onSkip = { setupOpen = false; context.openCamera() }
            )
        }
    }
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
        onChooseFile = { picker.launch(arrayOf("*/*")) },
        onSendFace = viewModel::startWatchFaceUpload,
        onFindFaces = { url -> context.open(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "No browser found.") },
        onCancelUpload = viewModel::cancelWatchFaceUpload,
        onConnect = viewModel::connect,
        onDisconnect = viewModel::disconnect,
        onForget = viewModel::forget,
        onFindWatch = viewModel::findWatch,
        onStopFindWatch = viewModel::stopFindWatch,
        onOpenCamera = { if (shutter != null) context.openCamera() else setupOpen = true },
        onOpenAutomation = onOpenAutomation,
        onOpenBattery = onOpenBattery,
        onOpenSettings = onOpenSettings
    )
}

private fun Context.openCamera() = open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "No camera app found.")

private fun Context.open(intent: Intent, missing: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, missing, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun WatchContent(
    state: WatchUiState,
    onBack: (() -> Unit)?,
    onOpenHealth: () -> Unit,
    onSync: () -> Unit,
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
    onOpenAutomation: () -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    nowProvider: () -> Long = System::currentTimeMillis
) {
    val spot = LocalSpotlight.current
    val connected = state.connection is ConnectionState.Connected || state.connection is ConnectionState.ConnectedUnknownProtocol
    var faceOpen by rememberSaveable { mutableStateOf(false) }
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Watch",
            subtitle = state.device?.let { it.name ?: it.address },
            onBack = onBack,
            actions = {
                IconButton(onClick = onOpenSettings, modifier = Modifier.clip(CircleShape).background(spot.tile)) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }
        )
        SyncRefreshBox(
            isSyncing = state.isSyncing,
            enabled = state.connection is ConnectionState.Connected,
            onSync = onSync,
            modifier = Modifier.weight(1f)
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "hero", contentType = "hero") {
                WatchHero(state, nowProvider())
            }
            item(key = "actions", contentType = "tiles") {
                val actions = buildList {
                    if (state.canFindWatch) {
                        if (state.ringing) {
                            add(QuickAction("Stop ringing", Icons.Rounded.NotificationsOff, onStopFindWatch, alert = true))
                        } else {
                            add(QuickAction("Find watch", Icons.Rounded.NotificationsActive, onFindWatch))
                        }
                        add(QuickAction("Camera", Icons.Rounded.PhotoCamera, onOpenCamera))
                    }
                    add(QuickAction("Automation", Icons.Rounded.Bolt, onOpenAutomation))
                    add(QuickAction("History", Icons.Rounded.BatteryChargingFull, onOpenBattery, "Battery history"))
                }
                QuickActions(actions, Modifier.padding(vertical = 8.dp))
            }
            item(key = "connection", contentType = "card") {
                SettingsCard {
                    ConnectionRow(state, connected, onConnect, onDisconnect)
                    SettingsDivider()
                    ActionRow("Connection health", onClick = onOpenHealth, icon = Icons.Rounded.HealthAndSafety)
                    SettingsDivider()
                    InfoRow(
                        "Last sync",
                        if (state.lastSyncMs > 0) relativeTimeText(nowProvider(), state.lastSyncMs) else "Never",
                        icon = Icons.Rounded.Sync
                    )
                    val next = nextAlarm(state.alarms, Instant.ofEpochMilli(nowProvider()).atZone(ZoneId.systemDefault()).toLocalDateTime())
                    if (next != null) {
                        SettingsDivider()
                        InfoRow("Next alarm", nextAlarmText(next, clockFormat()), icon = Icons.Rounded.Alarm)
                    }
                }
            }
            item(key = "face", contentType = "card") {
                FaceUploadCard(
                    state = state, connected = connected,
                    onChooseFile = onChooseFile, onSend = onSendFace, onFindFaces = onFindFaces, onCancel = onCancelUpload,
                    expanded = faceOpen, onToggle = { faceOpen = !faceOpen }
                )
            }
            item(key = "details", contentType = "card") {
                SettingsCard("Details", expanded = detailsOpen, onToggle = { detailsOpen = !detailsOpen }, icon = Icons.Rounded.Info) {
                    InfoRow("Firmware", state.firmware ?: "Not read yet")
                    SettingsDivider()
                    val face = state.watchFace
                    if (face != null) {
                        InfoRow("Face ID", face.plateId.toString())
                        SettingsDivider()
                        InfoRow("Screen", "${face.width} × ${face.height} px")
                        SettingsDivider()
                        InfoRow("Face type", face.type.toString())
                        SettingsDivider()
                        InfoRow("Largest face file", formatBytes(face.maxSizeBytes))
                    } else {
                        InfoRow("Face", if (connected) "Waiting for the watch" else "Connect to read it")
                    }
                    if (state.uploadFrames.isNotEmpty()) {
                        SettingsDivider()
                        Text(
                            "Last frames from the watch:\n" + state.uploadFrames.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            if (state.device != null) {
                item(key = "forget", contentType = "card") {
                    SettingsCard {
                        ActionRow(
                            "Forget watch", onClick = onForget,
                            subtitle = "Removes it from this app",
                            titleColor = MaterialTheme.colorScheme.error,
                            showChevron = false,
                            icon = Icons.Rounded.DeleteOutline,
                            iconTint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
        }
    }
}

/** The watch with its charge as a ring around it, the number under it. */
@Composable
private fun WatchHero(state: WatchUiState, now: Long) {
    val spot = LocalSpotlight.current
    val battery = state.battery.takeIf { state.device != null }
    val low = battery != null && battery < LOW_BATTERY
    val entered = rememberEntered()
    val sweep = animateFloatAsState(
        if (entered) (battery ?: 0) / 100f else 0f, tween(ENTRY_MS, easing = FastOutSlowInEasing), label = "charge"
    )
    // The ring sits on graphite in both themes, so the dark theme's red reads on it.
    val arc = if (low) SpotlightPalette.Dark.heart else spot.navAccent
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(272.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = if (battery != null) "Battery $battery%" else "Battery unknown"
                }
                .drawBehind {
                    val width = 18.dp.toPx()
                    val topLeft = Offset(width / 2, width / 2)
                    val bounds = Size(size.width - width, size.height - width)
                    // With nothing to show the graphite ring would be the heaviest thing on a white screen.
                    drawArc(if (battery != null) spot.navBar else spot.tile, 0f, 360f, false, topLeft, bounds, style = Stroke(width))
                    drawArc(arc, -90f, 360f * sweep.value, false, topLeft, bounds, style = Stroke(width * 0.6f, cap = StrokeCap.Round))
                },
            contentAlignment = Alignment.Center
        ) {
            WatchDrawing(now)
        }
        Spacer(Modifier.height(12.dp))
        if (battery != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${countUp(battery)}", style = SpotType.hero, color = spot.text, modifier = Modifier.alignByBaseline())
                Text("%", style = SpotType.value, color = spot.muted, modifier = Modifier.alignByBaseline().padding(start = 2.dp))
            }
            if (low) {
                Text("Low battery", style = MaterialTheme.typography.titleMedium, color = spot.heart)
            }
            state.timeLeft?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = spot.muted, textAlign = TextAlign.Center)
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                HeroFact(Icons.Rounded.WbSunny, "+${state.gainedToday}% today", "Charged today ${state.gainedToday}%")
                state.batteryAt?.let {
                    val ago = relativeTimeText(now, it)
                    HeroFact(Icons.Rounded.Schedule, ago, "Last reading $ago")
                }
            }
        } else {
            val none = state.device == null
            Text(
                if (none) "No watch yet" else "No reading yet",
                style = SpotType.headline, color = spot.text, textAlign = TextAlign.Center
            )
            Text(
                if (none) "Add one from Today" else "Connect to read the charge",
                style = MaterialTheme.typography.bodyLarge, color = spot.muted, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun HeroFact(icon: ImageVector, text: String, description: String) {
    val spot = LocalSpotlight.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = description }
    ) {
        Icon(icon, contentDescription = null, tint = spot.accentInk, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = SpotType.label, color = spot.text)
    }
}

/** The LS05: a round graphite watch showing the time. A picture, so it ignores the font size and screen readers. */
@Composable
private fun WatchDrawing(now: Long) {
    val accent = LocalSpotlight.current.accent
    val face = remember(accent) { SpotlightPalette.Dark.withAccent(accent) }
    val time = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val density = LocalDensity.current
    Box(Modifier.size(216.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strap = Size(84.dp.toPx(), size.height)
            drawRoundRect(face.tile, Offset(center.x - strap.width / 2, 0f), strap, CornerRadius(22.dp.toPx()))
            listOf(14.dp, 24.dp).forEach { inset ->
                listOf(inset.toPx(), size.height - inset.toPx()).forEach { y ->
                    drawLine(
                        face.navBar, Offset(center.x - 30.dp.toPx(), y), Offset(center.x + 30.dp.toPx(), y),
                        2.dp.toPx(), StrokeCap.Round
                    )
                }
            }
            val case = 82.dp.toPx()
            drawCircle(face.navMuted, 10.dp.toPx(), Offset(center.x + case - 5.dp.toPx(), center.y))
            drawCircle(Brush.linearGradient(listOf(face.navMuted, face.tile, face.navMuted)), case)
            drawCircle(face.navBar, case - 4.dp.toPx())
            drawCircle(face.ground, case - 11.dp.toPx())
        }
        CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(DAY.format(time).uppercase(), style = SpotType.foot.copy(letterSpacing = 1.sp), color = face.accentInk)
                Text(clockFormat().format(time).substringBefore(' '), style = SpotType.big, color = face.text, maxLines = 1)
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = face.accentInk, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private val DAY = DateTimeFormatter.ofPattern("EEE d")

private data class QuickAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val description: String = label,
    val alert: Boolean = false
)

/** Big buttons in one row, or two by two with large text. */
@Composable
private fun QuickActions(actions: List<QuickAction>, modifier: Modifier = Modifier) {
    val spot = LocalSpotlight.current
    val perRow = if (LocalDensity.current.fontScale > 1.3f) 2 else actions.size
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.chunked(perRow).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { action ->
                    val ink = if (action.alert) bestOn(spot.warn) else spot.text
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (action.alert) spot.warn else spot.card)
                            .clickable(role = Role.Button, onClick = action.onClick)
                            .semantics(mergeDescendants = true) { contentDescription = action.description }
                            .heightIn(min = 84.dp)
                            .padding(horizontal = 4.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(action.icon, contentDescription = null, tint = if (action.alert) ink else spot.accentInk)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            action.label, style = SpotType.foot, color = ink, textAlign = TextAlign.Center,
                            modifier = Modifier.clearAndSetSemantics {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionRow(state: WatchUiState, connected: Boolean, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    val spot = LocalSpotlight.current
    val dot = when (state.connection) {
        is ConnectionState.Connected, is ConnectionState.ConnectedUnknownProtocol -> spot.live
        is ConnectionState.Disconnected -> spot.muted
        else -> spot.warn
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
        }
        Spacer(Modifier.width(12.dp))
        Text(state.connection.describe(), style = MaterialTheme.typography.bodyLarge, color = spot.text, modifier = Modifier.weight(1f))
        if (connected) {
            TextButton(onClick = onDisconnect) { Text("Disconnect") }
        } else if (state.device != null) {
            TextButton(onClick = onConnect) { Text("Connect") }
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
    val caution = "A wrong file can break the face; the Haylou app can restore it."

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
    val inProgress = upload !is WatchFaceUploadState.Idle
    SettingsCard(
        "Watch face",
        note = caution,
        expanded = expanded || inProgress,
        onToggle = if (inProgress) null else onToggle,
        icon = Icons.Rounded.Watch
    ) {
        if (chosen != null && !busy) {
            val done = upload is WatchFaceUploadState.Done
            InfoRow(
                chosen.name,
                "${formatBytes(chosen.sizeBytes)} · ${formatDuration(Ls05Protocol.estimateWatchFaceUploadMs(chosen.sizeBytes, state.mtu))}",
                icon = Icons.Rounded.InsertDriveFile
            )
            // Once installed the watch has accepted it, so doubts about the file are moot.
            if (!done && !chosen.name.endsWith(".bin", ignoreCase = true)) {
                FaceNote("Not a .bin file. The watch may reject it.", WarnColor)
            }
            if (!done && !chosen.looksLikeFace) {
                FaceNote("Doesn't look like an LS05 face.", WarnColor)
            }
            SettingsDivider()
        }
        if (busy) {
            val progress = (upload as? WatchFaceUploadState.Sending)
                ?.let { it.sentChunks / it.totalChunks.toFloat() }
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    when (upload) {
                        is WatchFaceUploadState.Sending -> "Sending ${upload.sentChunks + 1} of ${upload.totalChunks}"
                        is WatchFaceUploadState.Finishing -> "Finishing"
                        else -> "Waiting for the watch"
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
                ActionRow("Cancel", onClick = onCancel, showChevron = false, icon = Icons.Rounded.Close)
            }
        } else {
            when (upload) {
                is WatchFaceUploadState.Done -> {
                    FaceNote("Watch face installed.", LocalSpotlight.current.text)
                    SettingsDivider()
                }
                is WatchFaceUploadState.Failed -> {
                    FaceNote("Not sent. ${upload.reason}", MaterialTheme.colorScheme.error)
                    SettingsDivider()
                }
                else -> Unit
            }
            if (chosen != null) {
                if (connected) {
                    val sentBefore = upload is WatchFaceUploadState.Done || upload is WatchFaceUploadState.Failed
                    ActionRow(
                        if (sentBefore) "Send again" else "Send to the watch",
                        onClick = { confirming = true }, showChevron = false, icon = Icons.Rounded.Upload
                    )
                } else {
                    FaceNote("Connect to send", LocalSpotlight.current.muted)
                }
                SettingsDivider()
            }
            ActionRow("Choose file", onClick = onChooseFile, showChevron = false, icon = Icons.Rounded.FolderOpen)
            SettingsDivider()
            ActionRow("Faces on Amazfit", onClick = { onFindFaces(AMAZFIT_FACES_URL) }, icon = Icons.Rounded.Language)
            SettingsDivider()
            ActionRow("Faces on WatchFaceBook", onClick = { onFindFaces(WATCHFACEBOOK_URL) }, icon = Icons.Rounded.Language)
        }
    }
}

@Composable
private fun FaceNote(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
    )
}

private fun readFile(context: Context, uri: Uri): Pair<String, ByteArray> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "face file"
    val bytes = try {
        context.contentResolver.openInputStream(uri)
            ?.use { WatchFaceFiles.readAtMost(it, WatchFaceFiles.MAX_PICK_BYTES) } ?: ByteArray(0)
    } catch (e: Exception) {
        ByteArray(0)
    }
    return name to bytes
}

/** Below this the ring turns red and the hero says the battery is low. */
private const val LOW_BATTERY = 20
