package com.solarsync.app.ble

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A low-power BLE scan that wakes the app when the saved watch advertises. This is the fallback for
 * phones where the companion association is missing, refused, or does not wake the app.
 *
 * The scan runs in the Bluetooth stack, not in our process, so it keeps working after Android kills the app.
 * [WatchRangeReceiver] gets the result, stops the scan and reconnects.
 */
@Singleton
class RangeWakeup @Inject constructor(@ApplicationContext private val context: Context) {

    @Volatile private var armedAddress: String? = null
    @Volatile private var armedAtMs: Long = 0L

    val address: String? get() = armedAddress

    private val scanner
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.bluetoothLeScanner

    private val adapterEnabled: Boolean
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true

    /** Starts the wake-up scan for [address]. Safe to call often; a running scan for the same watch is kept. */
    @SuppressLint("MissingPermission")
    fun arm(address: String): Boolean {
        if (!mayScan() || !adapterEnabled) return false
        if (!RangeWakeupPolicy.needsRearm(armedAddress, address, armedAtMs, System.currentTimeMillis())) return true
        disarm()
        val scanner = scanner ?: return false
        val filters = listOf(ScanFilter.Builder().setDeviceAddress(address).build())
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build()
        return try {
            scanner.startScan(filters, settings, pendingIntent())
            armedAddress = address
            armedAtMs = System.currentTimeMillis()
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot start the range scan", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Bad range scan request", e)
            false
        }
    }

    /** Stops the scan. Harmless when nothing is armed. */
    @SuppressLint("MissingPermission")
    fun disarm() {
        val wasArmed = armedAddress != null
        armedAddress = null
        armedAtMs = 0L
        if (!wasArmed || !mayScan()) return
        try {
            scanner?.stopScan(pendingIntent())
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot stop the range scan", e)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Bluetooth went off while stopping the range scan", e)
        }
    }

    private fun mayScan(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, WatchRangeReceiver::class.java).setAction(ACTION_RANGE)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    companion object {
        private const val TAG = "RangeWakeup"
        const val ACTION_RANGE = "com.solarsync.app.action.WATCH_IN_RANGE"
        private const val REQUEST_CODE = 41
    }
}
