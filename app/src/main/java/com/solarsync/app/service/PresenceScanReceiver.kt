package com.solarsync.app.service

import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlin.concurrent.thread

/**
 * Receives first-match results from the PendingIntent BLE scan fallback (see
 * PresenceScanFallback). Not exported: only our own PendingIntent reaches it. A sighting of
 * the saved watch means "in range": hand it to the repository, which reconnects when
 * auto-connect is on and the user has not disconnected. The scan is first-match, so it
 * stops itself after this delivery; if the watch is still not connected the next
 * connectSaved() call restarts presence observation (companion first, scan fallback second).
 */
class PresenceScanReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface PresenceEntryPoint {
        fun repository(): SensorRepository
    }

    override fun onReceive(context: Context, intent: Intent) {
        val error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, 0)
        if (error != 0) {
            Log.w(TAG, "Presence scan error: $error")
            return
        }
        val results = scanResults(intent)
        if (results.isEmpty()) return
        val pending = goAsync()
        val appContext = context.applicationContext
        thread(name = "presence-scan") {
            try {
                val repository = EntryPointAccessors.fromApplication(appContext, PresenceEntryPoint::class.java)
                    .repository()
                val saved = repository.savedDevice.value?.address ?: return@thread
                results.firstOrNull { it.device?.address.equals(saved, ignoreCase = true) }
                    ?.let { repository.onWatchInRange(it.device.address) }
            } catch (e: Exception) {
                Log.w(TAG, "Presence scan reconnect failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun scanResults(intent: Intent): List<ScanResult> {
        @Suppress("DEPRECATION")
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java)
        } else {
            intent.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)
        }
        return list.orEmpty()
    }

    private companion object {
        const val TAG = "PresenceScanReceiver"
    }
}
