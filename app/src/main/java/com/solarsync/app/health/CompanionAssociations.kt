package com.solarsync.app.health

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanFilter
import android.companion.AssociationInfo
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
class CompanionAssociations @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanFallback: PresenceScanFallback
) {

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

    /**
     * Asks Android to wake the app when the watch appears. Safe to call again; cheap to repeat
     * after boot, connect and app updates (that is the Phase 1 fix: it used to run only from
     * the Connection health screen). Companion observation first (API 31+, needs the
     * association); the PendingIntent BLE scan fallback when that cannot run. Returns what
     * actually started, so callers can log it; never throws.
     */
    @SuppressLint("MissingPermission")
    fun startObserving(address: String): PresenceResult {
        if (!isValidAddress(address)) return PresenceResult.Unavailable
        val strategy = decidePresenceStrategy(
            Build.VERSION.SDK_INT, isAvailable(), isAssociated(address), hasScanPermission()
        )
        return when (strategy) {
            PresenceStrategy.COMPANION -> {
                if (observeViaCompanion(address)) PresenceResult.CompanionObserving
                else if (scanFallback.start(address)) PresenceResult.PendingIntentScanStarted
                else PresenceResult.Unavailable
            }
            PresenceStrategy.PENDING_INTENT_SCAN ->
                if (scanFallback.start(address)) PresenceResult.PendingIntentScanStarted
                else PresenceResult.Unavailable
            PresenceStrategy.NONE -> PresenceResult.Unavailable
        }
    }

    /**
     * Companion observation for [address]. On API 33+ uses the AssociationInfo overload (the
     * String overload is deprecated there); below 33 the String overload is the only one.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun observeViaCompanion(address: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val cdm = manager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val info = associationInfo(address)
                if (info != null) cdm.startObservingDevicePresence(info) else cdm.startObservingDevicePresence(address)
            } else {
                @Suppress("DEPRECATION")
                cdm.startObservingDevicePresence(address)
            }
            scanFallback.stop() // companion observation owns presence now; stop the scan
            Log.i(TAG, "Observing watch presence via CompanionDeviceManager")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Cannot observe the watch", e)
            false
        }
    }

    /** Stops both presence mechanisms. Safe to call when neither is running. */
    @Suppress("DEPRECATION")
    fun stopPresenceObservation(address: String) {
        runCatching {
            val cdm = manager
            if (cdm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val info = associationInfo(address)
                    if (info != null) {
                        cdm.stopObservingDevicePresence(info)
                    } else {
                        cdm.stopObservingDevicePresence(address)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    cdm.stopObservingDevicePresence(address)
                }
            }
        }.onFailure { Log.w(TAG, "Cannot stop observing the watch", it) }
        scanFallback.stop()
    }

    /** The association for [address] on API 33+, or null when there is none. */
    private fun associationInfo(address: String): AssociationInfo? = try {
        manager?.myAssociations?.firstOrNull {
            it.deviceMacAddress?.toString().equals(address, ignoreCase = true)
        }
    } catch (e: Exception) {
        Log.w(TAG, "Cannot read associations", e)
        null
    }

    private fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

    /** Outcome of trying to unpair the watch from Android Bluetooth. */
    sealed interface BondRemoval {
        /** The bond is gone (Android 16+). */
        object Removed : BondRemoval

        /** This phone is older than Android 16: removeBond(int) does not exist. */
        object NotSupported : BondRemoval

        /** No companion association for this address, so there is no association id to remove. */
        object NoAssociation : BondRemoval

        /** Android refused or the call failed; the association removal still runs. */
        class Failed(val reason: String) : BondRemoval
    }

    /**
     * Unpairs the watch via CompanionDeviceManager.removeBond(int) — Android 16+ only.
     * compileSdk is 36, so the API-36 method is called directly (no reflection);
     * [isRemoveBondAvailable] gates it on older phones. Call BEFORE [disassociate], which
     * deletes the association (and with it the id removeBond needs). Never throws.
     * [disassociate] does NOT call this again: Forget watch calls it once, here.
     */
    @SuppressLint("NewApi") // gated by isRemoveBondAvailable(): SDK 36+ only, never called older
    fun removeBond(address: String): BondRemoval {
        if (!isRemoveBondAvailable()) return BondRemoval.NotSupported
        val cdm = manager ?: return BondRemoval.NoAssociation
        val id = associationInfo(address)?.id ?: return BondRemoval.NoAssociation
        return try {
            val removed = cdm.removeBond(id)
            if (!removed) BondRemoval.Failed("removeBond returned false") else BondRemoval.Removed
        } catch (e: Exception) {
            Log.w(TAG, "Cannot remove bond", e)
            BondRemoval.Failed(e.javaClass.simpleName)
        }
    }

    /**
     * Removes the association (and the presence observation) for [address]. On Android 16 and later the
     * Bluetooth bond goes too, so the phone does not keep pairing with the watch behind the app's back.
     */
    @Suppress("DEPRECATION")
    fun disassociate(address: String) {
        val cdm = manager ?: return
        stopPresenceObservation(address)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.myAssociations
                    .filter { it.deviceMacAddress?.toString().equals(address, ignoreCase = true) }
                    .forEach { association ->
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

    private companion object {
        const val TAG = "CompanionAssociations"
    }
}

/** True when [address] looks like a Bluetooth MAC address. */
internal fun isValidAddress(address: String) = BluetoothAdapter.checkBluetoothAddress(address)
