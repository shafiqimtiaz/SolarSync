package com.solarsync.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.solarsync.app.ble.GattCharInfo
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.LogEntry
import com.solarsync.app.ble.SavedDevice
import com.solarsync.app.ble.bluetoothDumpFileName
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.describe
import com.solarsync.app.ble.shortUuid
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.ui.components.ScreenGutter
import com.solarsync.app.ui.components.ActionRow
import com.solarsync.app.ui.components.ScreenHeader
import com.solarsync.app.ui.components.SectionTitle
import com.solarsync.app.ui.components.SegmentedToggle
import com.solarsync.app.ui.components.SettingsCard
import com.solarsync.app.ui.components.SettingsDivider
import com.solarsync.app.ui.components.SwitchRow
import com.solarsync.app.ui.components.SolarCard
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.viewmodel.DebugViewModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun DebugScreen(
    onBack: (() -> Unit)? = null,
    viewModel: DebugViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val entries by viewModel.log.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val savedDevice by viewModel.savedDevice.collectAsStateWithLifecycle()
    val writable by viewModel.writableCharacteristics.collectAsStateWithLifecycle()
    val unknownPackets by viewModel.unknownPacketCount.collectAsStateWithLifecycle(initialValue = 0)
    val isCapturing by viewModel.isCapturing.collectAsStateWithLifecycle()
    val packetCount by viewModel.packetCount.collectAsStateWithLifecycle()
    val sleepFrames by viewModel.sleepFrames.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    DebugContent(
        entries = entries,
        connectionState = connectionState,
        savedDevice = savedDevice,
        writable = writable,
        unknownPackets = unknownPackets,
        isCapturing = isCapturing,
        packetCount = packetCount,
        onBack = onBack,
        onClear = { viewModel.clearLog() },
        onStartCapture = { viewModel.startCapture() },
        onStopCapture = { viewModel.stopCapture() },
        onCopy = {
            scope.launch {
                try {
                    val text = withContext(Dispatchers.Default) { viewModel.buildExport(appVersionName(context), forClipboard = true) }
                    clipboard.setText(AnnotatedString(text))
                    Toast.makeText(context, "Newest part of the log copied", Toast.LENGTH_SHORT).show()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "Copy failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        },
        onShare = {
            scope.launch {
                try {
                    val file = withContext(Dispatchers.IO) { writeLog(context, viewModel.buildExport(appVersionName(context))) }
                    shareLog(context, file)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        },
        onSend = { characteristic, hex -> viewModel.sendRaw(characteristic, hex) },
        sleepFrameCount = sleepFrames.size,
        onShareSleepFrames = { shareSleepFrames(context, sleepFrames) }
    )
}

private enum class LogFilter { ALL, TX, RX, FACE }

private val FilterOptions = listOf(
    LogFilter.ALL to "All",
    LogFilter.TX to "TX",
    LogFilter.RX to "RX",
    LogFilter.FACE to "Watch face"
)

private const val FACE_SERVICE = "61ff"
private const val FACE_CHARACTERISTIC = "6101"
private const val COMMANDS_CHARACTERISTIC = "6001"

private fun LogEntry.matches(filter: LogFilter): Boolean = when (filter) {
    LogFilter.ALL -> true
    LogFilter.TX -> direction == LogEntry.Direction.TX
    LogFilter.RX -> direction == LogEntry.Direction.RX
    LogFilter.FACE -> serviceUuid == FACE_SERVICE || characteristic == FACE_CHARACTERISTIC
}

private fun GattCharInfo.friendlyLabel(): String = when ("${shortUuid(serviceUuid)}/${shortUuid(uuid)}") {
    "60ff/6001" -> "Commands (6001)"
    "61ff/6101" -> "Face data (6101)"
    "55ff/33f1" -> "Config (33f1)"
    else -> label
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugContent(
    entries: List<LogEntry>,
    connectionState: ConnectionState,
    savedDevice: SavedDevice?,
    writable: List<GattCharInfo>,
    onBack: (() -> Unit)?,
    onClear: () -> Unit,
    onCopy: () -> Unit = {},
    onShare: () -> Unit,
    onSend: (GattCharInfo?, String) -> String?,
    modifier: Modifier = Modifier,
    unknownPackets: Int = 0,
    isCapturing: Boolean = true,
    packetCount: Int = 0,
    onStartCapture: () -> Unit = {},
    onStopCapture: () -> Unit = {},
    sleepFrameCount: Int = 0,
    onShareSleepFrames: () -> Unit = {}
) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(-1) }
    var menuExpanded by remember { mutableStateOf(false) }
    var hexInput by rememberSaveable { mutableStateOf("") }
    var sendStatus by remember { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    var snoopHelpOpen by rememberSaveable { mutableStateOf(false) }
    var sendOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var selectedEntry by remember { mutableStateOf<LogEntry?>(null) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val shown = remember(entries, filter) {
        if (filter == LogFilter.ALL) entries else entries.filter { it.matches(filter) }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(entries.lastOrNull()?.id) {
        // Follow the log only while the reader is at the bottom; scrolling up to read must not be undone.
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
        val atBottom = info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 1
        if (entries.isNotEmpty() && atBottom) {
            listState.scrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
        }
    }

    val selected = writable.getOrNull(selectedIndex)
        ?: writable.firstOrNull { shortUuid(it.uuid) == COMMANDS_CHARACTERISTIC }
        ?: writable.firstOrNull()

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Bluetooth log",
            subtitle = savedDevice?.name,
            onBack = onBack,
            actions = {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear log")
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy log")
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Rounded.IosShare, contentDescription = "Share log as file")
                }
            }
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "status") {
                StatusCard(connectionState, savedDevice, packetCount, unknownPackets)
            }

            item(key = "record") {
                SettingsCard(title = "Recording") {
                    SwitchRow(
                        title = "Record what the app and watch send",
                        subtitle = "Keeps the last 2,000 entries.",
                        checked = isCapturing,
                        onCheckedChange = { if (it) onStartCapture() else onStopCapture() }
                    )
                    SettingsDivider()
                    ExpandRow("About this log", aboutOpen) { aboutOpen = !aboutOpen }
                    if (aboutOpen) {
                        HelpText(
                            "TX is a message from the app to the watch. RX is a message from the watch to the app. " +
                                "Commands go to 6001 and replies arrive on 6002. Each command shows its name; " +
                                "unrecognised ones show as UNKNOWN. The log holds up to 2,000 entries or 1 MB, " +
                                "and the oldest are dropped first. Copy puts the newest part on the clipboard; " +
                                "the share button saves all of it as a text file."
                        )
                    }
                }
            }

            if (sleepFrameCount > 0) {
                item(key = "sleep") {
                    SettingsCard(title = "Sleep frames") {
                        ActionRow(
                            title = "Share sleep frames",
                            subtitle = "The last $sleepFrameCount raw 0x1D/0x1E frames from the watch",
                            onClick = onShareSleepFrames
                        )
                    }
                }
            }

            item(key = "snoop") {
                SettingsCard(
                    title = "Phone Bluetooth log",
                    note = "The app cannot turn this on or read it. Turn it on in Developer Options, then restart Bluetooth."
                ) {
                    ActionRow(
                        title = "Open Developer Options",
                        onClick = { openDeveloperOptions(context) }
                    )
                    SettingsDivider()
                    ExpandRow("How to get it", snoopHelpOpen) { snoopHelpOpen = !snoopHelpOpen }
                    if (snoopHelpOpen) {
                        HelpText(
                            "1. In Developer Options, switch on \"Enable Bluetooth HCI snoop log\".\n" +
                                "2. Turn Bluetooth off and on.\n" +
                                "3. Do the action in Hello Haylou.\n" +
                                "4. From a computer, run adb bugreport and take the file " +
                                "FS/data/misc/bluetooth/logs/btsnoop_hci.log. On Samsung phones, " +
                                "dial *#9900# and run dumpstate instead."
                        )
                    }
                }
            }

            item(key = "send") {
                SettingsCard(title = "Send raw bytes (advanced)") {
                    ExpandRow(
                        title = "Only for testing",
                        expanded = sendOpen,
                        onToggle = { sendOpen = !sendOpen }
                    )
                    if (sendOpen) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Only for testing. Wrong bytes can change watch settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Box {
                                OutlinedButton(
                                    onClick = { menuExpanded = true },
                                    enabled = writable.isNotEmpty(),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = selected?.friendlyLabel() ?: "No writable characteristics found",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                                }
                                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                    writable.forEachIndexed { index, info ->
                                        DropdownMenuItem(
                                            text = { Text(info.friendlyLabel()) },
                                            onClick = {
                                                selectedIndex = index
                                                menuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = hexInput,
                                onValueChange = { hexInput = it },
                                label = { Text("Hex bytes, e.g. A2 or 04 07 E8") },
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { sendStatus = onSend(selected, hexInput) },
                                enabled = selected != null,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send")
                            }
                            sendStatus?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            item(key = "log-header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Log", modifier = Modifier.weight(1f), trailing = null)
                        TextButton(
                            onClick = {
                                scope.launch {
                                    listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
                                }
                            },
                            enabled = shown.isNotEmpty()
                        ) {
                            Text("Jump to latest")
                        }
                    }
                    SegmentedToggle(
                        options = FilterOptions,
                        selected = filter,
                        onSelect = { filter = it }
                    )
                }
            }

            if (shown.isEmpty()) {
                item(key = "log-empty") {
                    Text(
                        text = if (entries.isEmpty()) "Nothing recorded yet." else "No entries match this filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(shown, key = { it.id }, contentType = { "entry" }) { entry ->
                    LogRow(entry, onClick = { selectedEntry = entry })
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear the log?") },
            text = { Text("This removes all $packetCount recorded entries. Share or copy the log first if you need it.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }

    selectedEntry?.let { entry ->
        ModalBottomSheet(onDismissRequest = { selectedEntry = null }) {
            PacketSheetContent(
                entry = entry,
                onCopyBytes = {
                    clipboard.setText(AnnotatedString(entry.text))
                    selectedEntry = null
                },
                onCopyLine = {
                    clipboard.setText(AnnotatedString(entry.toLine()))
                    selectedEntry = null
                }
            )
        }
    }
}

@Composable
private fun StatusCard(
    connectionState: ConnectionState,
    savedDevice: SavedDevice?,
    packetCount: Int,
    unknownPackets: Int
) {
    val connected = connectionState is ConnectionState.Connected
    val dot = if (connected) BatteryColor else MaterialTheme.colorScheme.onSurfaceVariant
    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(dot, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(
                text = connectionState.describe(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = savedDevice?.address ?: "No watch saved",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "$packetCount packets held  ·  $unknownPackets unknown",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ExpandRow(title: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle, onClickLabel = if (expanded) "Collapse" else "Expand")
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HelpText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
    )
}

@Composable
private fun LogRow(entry: LogEntry, onClick: () -> Unit) {
    val badgeColor = when (entry.direction) {
        LogEntry.Direction.TX -> MaterialTheme.colorScheme.primary
        LogEntry.Direction.RX -> BatteryColor
        LogEntry.Direction.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeText = when (entry.direction) {
        LogEntry.Direction.TX -> "TX"
        LogEntry.Direction.RX -> "RX"
        LogEntry.Direction.INFO -> "INFO"
    }
    val channel = if (entry.serviceUuid.isNotEmpty()) "${entry.serviceUuid}/${entry.characteristic}" else entry.characteristic
    val opcode = if (entry.direction != LogEntry.Direction.INFO && entry.serviceUuid == "60ff") {
        entry.text.split(' ').firstOrNull()?.toIntOrNull(16)?.let { Ls05Protocol.opcodeName(it) }
    } else null
    val meta = listOfNotNull(entry.timeText, channel.ifEmpty { null }, opcode, entry.action).joinToString("  ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor.copy(alpha = 0.18f))
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = entry.text,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = if (entry.direction == LogEntry.Direction.INFO) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}


/** The sheet behind a log line: the whole packet, and both copy options. */
@Composable
internal fun PacketSheetContent(
    entry: LogEntry,
    onCopyBytes: () -> Unit,
    onCopyLine: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 32.dp)
    ) {
        Text("Packet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            "${entry.timeText}  ${entry.direction.name}  ${entry.characteristic}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(entry.text, color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onCopyBytes, shape = CircleShape) { Text("Copy bytes") }
            OutlinedButton(onClick = onCopyLine, shape = CircleShape) { Text("Copy line") }
        }
    }
}

internal fun appVersionName(context: Context): String {
    return try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (e: Exception) {
        "unknown"
    }
}

/** Writes the log into the cache folder. Disk work: call on the IO dispatcher. */
private fun writeLog(context: Context, text: String): File {
    val dir = File(context.cacheDir, "logs").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, bluetoothDumpFileName())
    file.writeText(text)
    return file
}

/** Opens Developer Options; falls back to a toast when the screen does not exist. */
private fun openDeveloperOptions(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "Developer Options not found on this device", Toast.LENGTH_LONG).show()
    }
}

private fun shareLog(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "SolarSync BLE log")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export BLE log"))
}

private fun shareSleepFrames(context: Context, frames: List<SleepFrameEntity>) {
    val zone = ZoneId.systemDefault()
    val text = frames.asReversed().joinToString("\n") {
        "${Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDateTime()} ${it.hex}"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "SolarSync sleep frames")
        putExtra(Intent.EXTRA_TEXT, "Time zone: $zone\n$text")
    }
    context.startActivity(Intent.createChooser(intent, "Share sleep frames"))
}
