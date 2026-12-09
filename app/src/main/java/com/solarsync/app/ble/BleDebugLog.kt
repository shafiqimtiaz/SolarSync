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
    val text: String
) {
    enum class Direction { TX, RX, INFO }

    val timeText: String
        get() = TIME_FORMAT.format(Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault()))

    fun toLine(): String = when (direction) {
        Direction.INFO -> "$timeText --  $text"
        else -> "$timeText ${direction.name}  $characteristic  $text"
    }

    companion object {
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}

/** In-memory ring buffer of BLE traffic, exposed as a StateFlow. */
class BleDebugLog(private val capacity: Int = 2000) {

    private val nextId = AtomicLong(0)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun tx(characteristic: UUID, data: ByteArray) =
        add(LogEntry.Direction.TX, shortUuid(characteristic), data.toSpacedHex())

    fun rx(characteristic: UUID, data: ByteArray) =
        add(LogEntry.Direction.RX, shortUuid(characteristic), data.toSpacedHex())

    fun info(message: String) = add(LogEntry.Direction.INFO, "", message)

    fun clear() {
        _entries.value = emptyList()
    }

    private fun add(direction: LogEntry.Direction, characteristic: String, text: String) {
        val entry = LogEntry(nextId.incrementAndGet(), System.currentTimeMillis(), direction, characteristic, text)
        _entries.update { current ->
            if (current.size >= capacity) current.drop(current.size - capacity + 1) + entry else current + entry
        }
    }
}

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
