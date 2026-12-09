package com.solarsync.app.viewmodel

import android.os.Build
import androidx.lifecycle.ViewModel
import com.solarsync.app.ble.GattCharInfo
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.describe
import com.solarsync.app.ble.parseHex
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class DebugViewModel @Inject constructor(
    private val connectionManager: HaylouConnectionManager
) : ViewModel() {

    val log = connectionManager.debugLog.entries
    val connectionState = connectionManager.connectionState
    val savedDevice = connectionManager.savedDevice
    val writableCharacteristics = connectionManager.writableCharacteristics

    fun clearLog() = connectionManager.debugLog.clear()

    /** Returns null on success, or an error message. */
    fun sendRaw(characteristic: GattCharInfo?, hex: String): String? {
        if (characteristic == null) return "Select a characteristic first"
        val bytes = parseHex(hex) ?: return "Invalid hex (use pairs like 01 A2 FF)"
        return if (connectionManager.sendRaw(characteristic, bytes)) null else "Not connected"
    }

    fun buildExport(appVersion: String): String {
        val device = savedDevice.value
        val sb = StringBuilder()
        sb.append("SolarSync BLE log\n")
        sb.append("Device name: ").append(device?.name ?: "(unknown)").append('\n')
        sb.append("Device address: ").append(device?.address ?: "(none)").append('\n')
        sb.append("Connection state: ").append(connectionState.value.describe()).append('\n')
        sb.append("Android version: ").append(Build.VERSION.RELEASE)
            .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("Phone model: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
        sb.append("App version: ").append(appVersion).append("\n\n")
        sb.append("== GATT services ==\n")
        val dump = connectionManager.servicesDump.value
        sb.append(if (dump.isEmpty()) "(none discovered)" else dump).append("\n\n")
        sb.append("== Log (TX = app to watch, RX = watch to app) ==\n")
        log.value.forEach { sb.append(it.toLine()).append('\n') }
        return sb.toString()
    }
}
