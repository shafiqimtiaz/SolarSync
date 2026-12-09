package com.solarsync.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.solarsync.app.ble.describe
import com.solarsync.app.ui.components.ScreenGutter
import com.solarsync.app.ui.components.ScreenHeader
import com.solarsync.app.ui.components.SolarCard
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.viewmodel.DebugViewModel
import java.io.File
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
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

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
                    val text = withContext(Dispatchers.Default) { viewModel.buildExport(appVersionName(context)) }
                    clipboard.setText(AnnotatedString(text))
                    Toast.makeText(context, "Log copied (${viewModel.packetCount.value} packets)", Toast.LENGTH_SHORT).show()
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
        onCopy = {
            scope.launch {
                try {
                    clipboard.setText(AnnotatedString(viewModel.buildExport(appVersionName(context))))
                    Toast.makeText(context, "Log copied", Toast.LENGTH_SHORT).show()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "Copy failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        },
        onSend = { characteristic, hex -> viewModel.sendRaw(characteristic, hex) }
    )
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
    onStopCapture: () -> Unit = {}
) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    var hexInput by rememberSaveable { mutableStateOf("") }
    var sendStatus by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var selectedEntry by remember { mutableStateOf<LogEntry?>(null) }
    val clipboard = LocalClipboardManager.current

    val listState = rememberLazyListState()
    LaunchedEffect(entries.lastOrNull()?.id) {
        // Follow the log only while the reader is at the bottom; scrolling up to read must not be undone.
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
        val atBottom = info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 1
        if (entries.isNotEmpty() && atBottom) {
            listState.scrollToItem(entries.lastIndex)
        }
    }

    val selected = writable.getOrNull(selectedIndex)

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Debug",
            subtitle = "BLE INSPECTOR",
            accent = SleepColor,
            onBack = onBack,
            actions = {
                IconButton(onClick = onClear) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear log")
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy log")
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Rounded.IosShare, contentDescription = "Share log")
                }
            }
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = ScreenGutter)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = savedDevice?.name ?: "(no device)",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = savedDevice?.address ?: "(none)",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "State: ${connectionState.describe()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (connectionState is ConnectionState.Connected) BatteryColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Unknown packets: $unknownPackets",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Bluetooth dump",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "In-app GATT capture: every write and notify, with channel, bytes and trigger. " +
                        "Watch channel is 60ff / 6001 write, 6002 notify (LS05-1); each packet is labelled " +
                        "with its opcode name, unknown opcodes show as UNKNOWN. " +
                        "Copy puts the whole log (with header) on the clipboard; Export shares it as a .log text file. " +
                        "$packetCount packets held (max 2000 entries / 1 MB payload, oldest drop first).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { if (isCapturing) onStopCapture() else onStartCapture() },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(if (isCapturing) "Stop capture" else "Start capture")
                    }
                    OutlinedButton(onClick = onShare, shape = MaterialTheme.shapes.small) {
                        Text("Export")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCopy, shape = MaterialTheme.shapes.small) {
                        Text("Copy")
                    }
                    OutlinedButton(onClick = onClear, shape = MaterialTheme.shapes.small) {
                        Text("Clear")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isCapturing) "Capturing: ON (a sync is recorded by default)" else "Capturing: OFF",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCapturing) BatteryColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "System HCI snoop log",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "SolarSync cannot turn this on or read it: the file lives in a system folder and needs " +
                        "the \"Enable Bluetooth HCI snoop log\" switch in Developer Options plus a Bluetooth restart. " +
                        "Turn it on, do the action in Hello Haylou, then pull it from a computer with " +
                        "adb bugreport (FS/data/misc/bluetooth/logs/btsnoop_hci.log) or Samsung *#9900# dumpstate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { openDeveloperOptions(context) },
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Open Developer Options")
                }
            }

            Box {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    enabled = writable.isNotEmpty(),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selected?.label ?: "No writable characteristics discovered",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    writable.forEachIndexed { index, info ->
                        DropdownMenuItem(
                            text = { Text(info.label, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            onClick = {
                                selectedIndex = index
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { hexInput = it },
                    label = { Text("Hex bytes, e.g. A2 or 04 07 E8") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { sendStatus = onSend(selected, hexInput) },
                    enabled = selected != null,
                    shape = CircleShape
                ) {
                    Text("Send")
                }
            }
            sendStatus?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                shape = MaterialTheme.shapes.medium,
                color = Color(0xFF090C11),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(entries, key = { it.id }, contentType = { "line" }) { entry ->
                        Text(
                            text = entry.toLine(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = when (entry.direction) {
                                LogEntry.Direction.TX -> MaterialTheme.colorScheme.primary
                                LogEntry.Direction.RX -> BatteryColor
                                LogEntry.Direction.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedEntry = entry }
                        )
                    }
                }
            }
        }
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
        Text("Packet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "${entry.timeText}  ${entry.direction.name}  ${entry.characteristic}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(entry.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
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
