package com.solarsync.app.health

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanFilter
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wraps CompanionDeviceManager. An association tells Android this app belongs to the watch: the app is then
 * exempt from several background limits and is woken when the watch comes in range. Every call is guarded,
 * so a phone that lacks or misbehaves with the feature just reports "not available".
 */
@Singleton
class CompanionAssociations @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager: CompanionDeviceManager?
        get() = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager

    fun isAvailable(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP) && manager != null

    @Suppress("DEPRECATION")
    fun isAssociated(address: String): Boolean = try {
        val cdm = manager
        if (cdm == null) false
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cdm.myAssociations.any { it.deviceMacAddress?.toString().equals(address, ignoreCase = true) }
        } else {
            cdm.associations.any { it.equals(address, ignoreCase = true) }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Cannot read associations", e)
        false
    }

    /**
     * Asks Android to show its "allow this app to manage the watch" dialog. [onPending] gets the dialog to launch
     * (on any thread); [onCreated] is called when Android created the association without a dialog; [onFailure]
     * gets a reason in words. On Android 12+ the request uses the watch role; if the phone refuses that, it
     * retries as a plain association.
     */
    fun associate(address: String, onPending: (IntentSender) -> Unit, onCreated: () -> Unit, onFailure: (String) -> Unit) {
        val cdm = manager
        if (cdm == null) {
            onFailure("Not available on this phone")
            return
        }
        val callback = object : CompanionDeviceManager.Callback() {
            @Deprecated("Replaced by onAssociationPending on Android 13+")
            override fun onDeviceFound(chooserLauncher: IntentSender) = onPending(chooserLauncher)
            override fun onAssociationPending(intentSender: IntentSender) = onPending(intentSender)
            override fun onAssociationCreated(associationInfo: android.companion.AssociationInfo) = onCreated()
            override fun onFailure(error: CharSequence?) = onFailure(error?.toString() ?: "Android could not find the watch")
        }
        try {
            start(cdm, buildRequest(address, withWatchProfile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S), callback)
        } catch (e: SecurityException) {
            Log.w(TAG, "Watch role refused; retrying without it", e)
            try {
                start(cdm, buildRequest(address, withWatchProfile = false), callback)
            } catch (e2: Exception) {
                Log.w(TAG, "Cannot associate", e2)
                onFailure("Android refused the request")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cannot associate", e)
            onFailure("Android refused the request")
        }
    }

    private fun start(cdm: CompanionDeviceManager, request: AssociationRequest, callback: CompanionDeviceManager.Callback) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cdm.associate(request, Executor { Handler(Looper.getMainLooper()).post(it) }, callback)
        } else {
            @Suppress("DEPRECATION")
            cdm.associate(request, callback, null)
        }
    }

    /** Matches the saved address only, as a classic/bonded device and as an advertising LE device. */
    private fun buildRequest(address: String, withWatchProfile: Boolean): AssociationRequest {
        val builder = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
            .addDeviceFilter(
                BluetoothLeDeviceFilter.Builder().setScanFilter(ScanFilter.Builder().setDeviceAddress(address).build()).build()
            )
            .setSingleDevice(true)
        if (withWatchProfile && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setDeviceProfile(AssociationRequest.DEVICE_PROFILE_WATCH)
        }
        return builder.build()
    }

    /** Asks Android to wake the app when the watch appears. Safe to call again; needs an association. */
    @SuppressLint("MissingPermission")
    fun startObserving(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            manager?.startObservingDevicePresence(address)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot observe the watch", e)
        }
    }

    /**
     * Removes the association (and the presence observation) for [address]. On Android 16 and later the
     * Bluetooth bond goes too, so the phone does not keep pairing with the watch behind the app's back.
     */
    @Suppress("DEPRECATION")
    fun disassociate(address: String) {
        val cdm = manager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { cdm.stopObservingDevicePresence(address) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.myAssociations
                    .filter { it.deviceMacAddress?.toString().equals(address, ignoreCase = true) }
                    .forEach { association ->
                        if (Build.VERSION.SDK_INT >= ANDROID_16) removeBond(cdm, association.id)
                        runCatching { cdm.disassociate(association.id) }
                            .onFailure { Log.w(TAG, "Cannot remove association ${association.id}", it) }
                    }
            } else {
                cdm.associations.filter { it.equals(address, ignoreCase = true) }.forEach { cdm.disassociate(it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cannot remove the association", e)
        }
    }

    /** Android 16: unpair the watch. A failure here leaves the association removal to run. */
    @RequiresApi(ANDROID_16)
    private fun removeBond(cdm: CompanionDeviceManager, associationId: Int) {
        try {
            val removed = cdm.removeBond(associationId)
            Log.i(TAG, "Bluetooth bond for association $associationId removed: $removed")
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to remove the bond", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "No association with id $associationId", e)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot remove the bond", e)
        }
    }

    private companion object {
        const val TAG = "CompanionAssociations"

        /** Android 16 (Baklava) is the first version with [CompanionDeviceManager.removeBond]. */
        const val ANDROID_16 = 36
    }
}

/** True when [address] looks like a Bluetooth MAC address. */
internal fun isValidAddress(address: String) = BluetoothAdapter.checkBluetoothAddress(address)
