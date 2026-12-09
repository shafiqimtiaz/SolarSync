package com.solarsync.app.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.le.BluetoothLeScanner
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Receives one result from the [RangeWakeup] scan and reconnects. Android starts the process for this
 * broadcast, so it also runs after the app was killed. The scan is stopped at once: the normal reconnect
 * loop takes over from here.
 */
@AndroidEntryPoint
class WatchRangeReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: SensorRepository
    @Inject lateinit var rangeWakeup: RangeWakeup

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RangeWakeup.ACTION_RANGE) return
        rangeWakeup.disarm()

        val error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, NO_ERROR)
        if (error != NO_ERROR) {
            Log.w(TAG, "Range scan failed with error $error")
            return
        }
        // A pending-intent scan result carries the device (and its RSSI) in these extras.
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        // Fall back to the saved watch when the phone sends no device extra.
        val address = device?.address ?: repository.savedDevice.value?.address
        if (address == null) {
            Log.w(TAG, "Range scan result without an address")
            return
        }
        Log.i(TAG, "Watch $address is in range (${intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, 0)} dBm); reconnecting")
        repository.onWatchInRange(address)
    }

    private companion object {
        const val TAG = "WatchRangeReceiver"
        const val NO_ERROR = Int.MIN_VALUE
    }
}
