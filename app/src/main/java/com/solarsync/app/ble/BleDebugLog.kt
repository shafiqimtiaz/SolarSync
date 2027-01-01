package com.solarsync.app.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/** A device found while scanning. */
data class ScannedDevice(
    val name: String?,
    val address: String,
    /** Signal strength in dBm; null for paired/connected entries not seen in a scan. */
    val rssi: Int? = null,
    val source: Source = Source.SCAN
) {
    enum class Source { SCAN, PAIRED, CONNECTED }

    /** True if the advertised name looks like a Haylou / Solar watch. */
    val isLikelyWatch: Boolean
        get() {
            val n = name?.lowercase() ?: return false
            return WATCH_NAME_HINTS.any { n.contains(it) }
        }

    companion object {
        val WATCH_NAME_HINTS = listOf("haylou", "ls05", "ls02", "solar", "smart watch")
    }
}

/** The watch the user picked, persisted across launches. */
data class SavedDevice(
    val address: String,
    val name: String?
)

/** A discovered GATT characteristic (used by the Debug screen). */
data class GattCharInfo(
    val serviceUuid: UUID,
    val uuid: UUID,
    val properties: Int
) {
    val label: String
        get() = "${shortUuid(serviceUuid)} / ${shortUuid(uuid)}  [${describeProperties(properties)}]"
}

data class LogEntry(
    val id: Long,
    val timeMs: Long,
    val direction: Direction,
    val characteristic: String,
    val text: String,
    /** Short service UUID ("60ff") when known; "" for INFO entries. Channel-agnostic: no protocol meaning attached. */
    val serviceUuid: String = "",
    /** BluetoothGattCharacteristic.instanceId when known. NOT the ATT handle: Android does not expose it. */
    val instanceId: Int? = null,
    /** User-level trigger that caused this packet ("sync", "manual send", ...), if known. */
    val action: String? = null,
    /** Payload byte count (0 for INFO). Used for the storage cap. */
    val byteCount: Int = 0
) {
    enum class Direction { TX, RX, INFO }

    val timeText: String
        get() = TIME_FORMAT.format(Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault()))

    fun toLine(): String {
        val charPart = if (serviceUuid.isNotEmpty()) "$serviceUuid/$characteristic" else characteristic
        val actionPart = if (action != null) " [$action]" else ""
        // Phase 1: label the opcode on the LS05-1 command channel (60ff) so unmapped opcodes
        // stand out in the log/export. Other services (e.g. 55ff config blob) stay unlabeled:
        // the first byte there is not a command.
        val opcodePart = if (direction != Direction.INFO && serviceUuid == "60ff") {
            text.split(' ').firstOrNull()?.toIntOrNull(16)?.let { " // ${Ls05Protocol.opcodeName(it)}" } ?: ""
        } else ""
        return when (direction) {
            Direction.INFO -> "$timeText --  $text$actionPart"
            else -> "$timeText ${direction.name}  $charPart$actionPart  $text$opcodePart"
        }
    }

    companion object {
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}

/**
 * In-memory ring buffer of BLE traffic, exposed as a StateFlow.
 * This is an in-app packet capture: it logs what SolarSync itself writes and
 * receives over GATT (service/characteristic UUID, bytes, timestamp, trigger).
 * It deliberately does NOT read the system HCI snoop log (/data/misc/bluetooth/logs):
 * a normal app cannot enable or read that file (Developer Options toggle +
 * Bluetooth restart + root/adb bugreport to pull, no public API). The Debug
 * screen offers guidance for that instead of pretending to read it.
 *
 * Storage is capped two ways so capture cannot fill storage: at most [capacity]
 * entries, and at most [maxPayloadBytes] of TX/RX payload (oldest packets drop
 * first; INFO lines never count toward the byte cap and are never evicted by it).
 * Capture starts ON so a sync is recorded by default; the user can stop it
 * from the Debug screen (TX/RX are then dropped, INFO lines still logged).
 * The text of forwarded notifications is never logged, only their frame headers.
 */
class BleDebugLog(
    private val capacity: Int = 2000,
    private val maxPayloadBytes: Int = 1_000_000
) {

    private val nextId = AtomicLong(0)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val _isCapturing = MutableStateFlow(true)
    /** False after [stopCapture] until [startCapture]; TX/RX are dropped while off. */
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _packetCount = MutableStateFlow(0)
    /** TX + RX entries currently held (INFO lines excluded). */
    val packetCount: StateFlow<Int> = _packetCount.asStateFlow()

    /** Action of the most recent TX, for tagging the reply that follows it. */
    @Volatile private var lastTxAction: String? = null
    @Volatile private var lastTxActionMs: Long = 0

    fun startCapture() {
        if (!_isCapturing.value) {
            _isCapturing.value = true
            info("Capture started")
        }
    }

    fun stopCapture() {
        if (_isCapturing.value) {
            _isCapturing.value = false
            info("Capture stopped")
        }
    }

    /** TX without a known service (kept for existing callers). */
    fun tx(characteristic: UUID, data: ByteArray) =
        tx(null, characteristic, data, null, null)

    fun tx(
        serviceUuid: UUID?,
        characteristic: UUID,
        data: ByteArray,
        instanceId: Int? = null,
        /** User-level trigger ("sync", "manual send", ...); null when unknown. */
        action: String? = null
    ) {
        if (!_isCapturing.value) return
        if (action != null) {
            lastTxAction = action
            lastTxActionMs = System.currentTimeMillis()
        }
        add(
            LogEntry.Direction.TX,
            serviceUuid?.let(::shortUuid) ?: "",
            shortUuid(characteristic),
            if (action == ACTION_NOTIFICATION) redactedNotificationHex(data) else data.toSpacedHex(),
            data.size,
            instanceId,
            action
        )
    }

    /** RX without a known service (kept for existing callers). */
    fun rx(characteristic: UUID, data: ByteArray) =
        rx(null, characteristic, data, null)

    fun rx(
        serviceUuid: UUID?,
        characteristic: UUID,
        data: ByteArray,
        instanceId: Int? = null
    ) {
        if (!_isCapturing.value) return
        add(
            LogEntry.Direction.RX,
            serviceUuid?.let(::shortUuid) ?: "",
            shortUuid(characteristic),
            data.toSpacedHex(),
            data.size,
            instanceId,
            // Tag the reply with the trigger of the request it answers, if recent.
            if (System.currentTimeMillis() - lastTxActionMs <= LAST_ACTION_WINDOW_MS) lastTxAction else null
        )
    }

    fun info(message: String) =
        add(LogEntry.Direction.INFO, "", "", message, 0, null, null)

    fun clear() {
        _entries.value = emptyList()
        _packetCount.value = 0
        lastTxAction = null
        lastTxActionMs = 0
    }

    /** All entries as export text, oldest first, one line each. */
    fun exportText(): String {
        val lines = _entries.value.map { it.toLine() }
        return if (lines.isEmpty()) "" else lines.joinToString("\n", postfix = "\n")
    }

    private fun add(
        direction: LogEntry.Direction,
        serviceUuid: String,
        characteristic: String,
        text: String,
        byteCount: Int,
        instanceId: Int?,
        action: String?
    ) {
        val entry = LogEntry(
            nextId.incrementAndGet(), System.currentTimeMillis(), direction,
            characteristic, text, serviceUuid, instanceId, action, byteCount
        )
        _entries.update { current ->
            var list = if (current.size >= capacity) current.drop(current.size - capacity + 1) else current
            list = list + entry
            if (byteCount > 0) {
                var payload = list.sumOf { it.byteCount }
                while (payload > maxPayloadBytes) {
                    val oldestPacket = list.indexOfFirst { it.direction != LogEntry.Direction.INFO }
                    if (oldestPacket < 0) break
                    payload -= list[oldestPacket].byteCount
                    list = list.toMutableList().also { it.removeAt(oldestPacket) }
                }
            }
            list
        }
        _packetCount.value = _entries.value.count { it.direction != LogEntry.Direction.INFO }
    }

    companion object {
        /** How long a TX action stays attached to following RX entries. */
        const val LAST_ACTION_WINDOW_MS = 30_000L

        /** Action of forwarded phone notifications. Their text is never written to the log (see [redactedNotificationHex]). */
        const val ACTION_NOTIFICATION = "notification"
    }
}

/**
 * Hex of a notification frame with the message text hidden, so a shared log never holds private messages
 * or sign-in codes. Keeps the frame header: `0F 00 <type> <len>` on the first frame, `0F <seq>` after it.
 */
fun redactedNotificationHex(data: ByteArray): String {
    val header = if (data.size >= 2 && data[1].toInt() == 0x00) 4 else 2
    val kept = data.copyOfRange(0, minOf(header, data.size))
    val hidden = data.size - kept.size
    return if (hidden == 0) kept.toSpacedHex() else "${kept.toSpacedHex()} <$hidden bytes of text hidden>"
}

/** The last of [lines] that fit in [maxChars], in order. */
fun newestLines(lines: List<String>, maxChars: Int): String {
    var left = maxChars
    return lines.takeLastWhile { line -> (left >= line.length + 1).also { left -= line.length + 1 } }.joinToString("\n")
}

/** Timestamped export name, e.g. "solarsync-bt-dump-20261209-155812.log". */
fun bluetoothDumpFileName(nowMs: Long = System.currentTimeMillis()): String {
    val fmt = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    return "solarsync-bt-dump-" + fmt.format(Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())) + ".log"
}

// NOTE: no btsnoop export on purpose. A btsnoop file is HCI framing ("btsnoop\0"
// header + HCI packets); what is captured here is GATT-level traffic. Writing a
// btsnoop header around GATT packets would fake HCI data, so export stays plain text.

private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805f9b34fb"

/** "000055ff-0000-1000-8000-00805f9b34fb" -> "55ff"; non-base UUIDs are returned in full. */
fun shortUuid(uuid: UUID): String {
    val s = uuid.toString()
    return if (s.startsWith("0000") && s.endsWith(BASE_UUID_SUFFIX)) s.substring(4, 8) else s
}

fun ByteArray.toSpacedHex(): String = joinToString(" ") { "%02X".format(it) }

/** Parses hex like "01 02 0A" or "0x01,0x02"; returns null if invalid or empty. */
fun parseHex(input: String): ByteArray? {
    val cleaned = input.replace("0x", "", ignoreCase = true)
        .filter { !it.isWhitespace() && it != ',' }
    if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
    if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return ByteArray(cleaned.length / 2) { i ->
        cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}

fun describeProperties(p: Int): String {
    val parts = mutableListOf<String>()
    if ((p and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_READ) != 0) parts.add("read")
    if ((p and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) parts.add("write")
    if ((p and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) parts.add("writeNoResponse")
    if ((p and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) parts.add("notify")
    if ((p and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) parts.add("indicate")
    return parts.joinToString(",")
}

fun HaylouConnectionManager.ConnectionState.describe(): String = when (this) {
    is HaylouConnectionManager.ConnectionState.Disconnected -> "Disconnected"
    is HaylouConnectionManager.ConnectionState.BluetoothOff -> "Bluetooth is off"
    is HaylouConnectionManager.ConnectionState.Scanning -> "Scanning"
    is HaylouConnectionManager.ConnectionState.Connecting -> "Connecting"
    is HaylouConnectionManager.ConnectionState.Connected -> "Connected"
    is HaylouConnectionManager.ConnectionState.ConnectedUnknownProtocol -> "Connected (unknown protocol)"
    is HaylouConnectionManager.ConnectionState.Reconnecting -> "Reconnecting (attempt $attempt)"
    is HaylouConnectionManager.ConnectionState.Error -> "Error: $message"
}
