package com.solarsync.app.viewmodel

import android.os.Build
import androidx.lifecycle.ViewModel
import com.solarsync.app.ble.GattCharInfo
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.describe
import com.solarsync.app.ble.newestLines
import com.solarsync.app.ble.parseHex
import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class DebugViewModel @Inject constructor(
    private val connectionManager: HaylouConnectionManager,
    private val repository: SensorRepository
) : ViewModel() {

    val log = connectionManager.debugLog.entries
    val connectionState = connectionManager.connectionState
    val savedDevice = connectionManager.savedDevice
    val writableCharacteristics = connectionManager.writableCharacteristics

    /** Bluetooth dump capture: starts ON so a sync is recorded by default. */
    val isCapturing = connectionManager.debugLog.isCapturing
    /** Live TX + RX packet count in the capture. */
    val packetCount = connectionManager.debugLog.packetCount

    fun startCapture() = connectionManager.debugLog.startCapture()
    fun stopCapture() = connectionManager.debugLog.stopCapture()

    val unknownPacketCount = repository.unknownPacketCount

    /** The last 100 raw LS05-1 sleep frames (0x1D/0x1E), newest first. */
    val sleepFrames = repository.sleepFrames

    fun clearLog() = connectionManager.debugLog.clear()

    /** Returns null on success, or an error message. */
    fun sendRaw(characteristic: GattCharInfo?, hex: String): String? {
        if (characteristic == null) return "Select a characteristic first"
        val bytes = parseHex(hex) ?: return "Invalid hex (use pairs like 01 A2 FF)"
        return connectionManager.sendRaw(characteristic, bytes)
    }

    /** Builds the shareable log text on the Default dispatcher (it can be large). */
    /** The whole log, or for the clipboard, which takes about 1 MB, only its newest lines and no raw packets. */
    suspend fun buildExport(appVersion: String, forClipboard: Boolean = false): String = withContext(Dispatchers.Default) {
        val device = savedDevice.value
        val sb = StringBuilder()
        sb.append("SolarSync BLE log\n")
        sb.append("Device name: ").append(device?.name ?: "(unknown)").append('\n')
        sb.append("Device address: ").append(device?.address ?: "(none)").append('\n')
        sb.append("Watch model: ").append(repository.watchModel.value).append('\n')
        sb.append("Firmware: ").append(repository.firmwareVersion.value ?: "(not read yet)").append('\n')
        sb.append("Connection state: ").append(connectionState.value.describe()).append('\n')
        sb.append("Android version: ").append(Build.VERSION.RELEASE)
            .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("Phone model: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
        sb.append("App version: ").append(appVersion).append('\n')
        sb.append("Capture: ").append(if (connectionManager.debugLog.isCapturing.value) "ON" else "OFF")
            .append(" (").append(connectionManager.debugLog.packetCount.value).append(" packets)\n\n")
        sb.append("== GATT services ==\n")
        val dump = connectionManager.servicesDump.value
        sb.append(if (dump.isEmpty()) "(none discovered)" else dump).append("\n\n")
        sb.append("== Log (TX = app to watch, RX = watch to app) ==\n")
        if (forClipboard) return@withContext sb.append(newestLines(log.value.map { it.toLine() }, CLIPBOARD_LOG_CHARS)).toString()
        log.value.forEach { sb.append(it.toLine()).append('\n') }
        val raw = repository.getRawPacketsSince(System.currentTimeMillis() - RAW_EXPORT_WINDOW_MS)
        sb.append("\n== Raw packets, last 14 days (time characteristic hex decoded) ==\n")
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
        raw.forEach {
            sb.append(fmt.format(Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault())))
                .append(' ').append(it.characteristic)
                .append(' ').append(it.hex)
                .append(if (it.decoded) " decoded" else " UNKNOWN")
                .append('\n')
        }
        sb.toString()
    }

    private companion object {
        const val RAW_EXPORT_WINDOW_MS = 14 * DAY_MS
        const val CLIPBOARD_LOG_CHARS = 200_000
    }
}
