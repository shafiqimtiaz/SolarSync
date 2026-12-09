package com.solarsync.app.health

import android.Manifest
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
import com.solarsync.app.service.PresenceScanReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PendingIntent BLE scan fallback for watch presence.
 *
 * CompanionDeviceManager observation is the primary wake-up, but it needs an association and
 * API 31+. When it cannot run, this starts a filtered first-match BLE scan whose results are
 * delivered to [PresenceScanReceiver] via PendingIntent — Android delivers those even if the
 * app process was killed, so the receiver can reconnect. Low-power mode + first-match only:
 * the scan stops itself after the first sighting of the watch (see the receiver, which
 * restarts the scan only when the watch is still not connected).
 *
 * Stopped on forget (see [CompanionAssociations.disassociate]) and whenever companion
 * observation takes over. Never started twice: [start] is a no-op while running.
 */
@Singleton
class PresenceScanFallback @Inject constructor(
    @ApplicationContext private val context: Context
) {

    @Volatile var isRunning: Boolean = false
        private set

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE, Intent(context, PresenceScanReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Starts the fallback scan for [address]. Returns false when it could not be started. */
    fun start(address: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        if (isRunning) return true
        if (!isValidAddress(address)) return false
        if (!hasScanPermission()) {
            Log.w(TAG, "No scan permission; cannot start presence scan fallback")
            return false
        }
        val scanner = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)
            ?.adapter?.bluetoothLeScanner ?: return false
        val filter = ScanFilter.Builder().setDeviceAddress(address).build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_FIRST_MATCH)
            .build()
        return try {
            scanner.startScan(listOf(filter), settings, pendingIntent())
            isRunning = true
            Log.i(TAG, "Presence scan fallback started for $address")
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Presence scan fallback refused", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Presence scan fallback rejected", e)
            false
        }
    }

    /** Stops the fallback scan. Safe to call when it is not running. */
    fun stop() {
        if (!isRunning) return
        isRunning = false
        try {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)
                ?.adapter?.bluetoothLeScanner?.stopScan(pendingIntent())
        } catch (e: Exception) {
            Log.w(TAG, "Cannot stop presence scan fallback", e)
        }
    }

    private fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

    companion object {
        const val TAG = "PresenceScanFallback"
        const val REQUEST_CODE = 11
    }
}
