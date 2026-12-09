package com.solarsync.app.health

import android.os.Build

/**
 * Phase 1 reconnect hardening: how SolarSync stays woken when the watch comes back in range.
 *
 * Audit finding: [CompanionAssociations.startObserving] was only called from the Connection
 * health screen refresh and the association dialog result. Nothing called it on connect, on
 * boot, or after an app update, so a killed process could sit unobserved until the user opened
 * that screen. The reconnect loop in HaylouConnectionManager only runs while the process is
 * alive; the exact sync alarm is the only other wake-up. This module decides, in pure code,
 * which presence mechanism to use so the choice is unit-tested:
 *
 * 1. CompanionDeviceManager presence observation (API 31+), when the watch is associated.
 *    Android binds WatchPresenceService when the watch appears, even if the app was closed.
 * 2. PendingIntent BLE scan fallback (API 26+): BluetoothLeScanner delivers first-match scan
 *    results to PresenceScanReceiver even if the process was killed. Used when there is no
 *    association (or companion observing failed) but the app may scan.
 * 3. Nothing, when neither mechanism is available.
 *
 * No transport rewrite: the GATT operation queue in HaylouConnectionManager is unchanged.
 */
enum class PresenceStrategy { COMPANION, PENDING_INTENT_SCAN, NONE }

/** Outcome of asking Android to watch for the saved watch. */
sealed interface PresenceResult {
    /** CompanionDeviceManager is observing; WatchPresenceService fires on appearance. */
    object CompanionObserving : PresenceResult

    /** No companion observation; the PendingIntent BLE scan fallback is running instead. */
    object PendingIntentScanStarted : PresenceResult

    /** Neither mechanism could be started (no association and no scan permission, or too old). */
    object Unavailable : PresenceResult
}

/** Android 16 (Baklava) API level: CompanionDeviceManager.removeBond(int) needs it. */
const val ANDROID_16_API_LEVEL = 36

/** True when CompanionDeviceManager.removeBond(int) exists on this phone. */
fun isRemoveBondAvailable(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= ANDROID_16_API_LEVEL

/**
 * Pure choice of presence mechanism. Companion observing wins when it can run; the
 * PendingIntent scan is the fallback for an unassociated watch (or a phone where companion
 * observing is unavailable). [hasScanPermission] is BLUETOOTH_SCAN on API 31+ (requested
 * in MainActivity), ACCESS_FINE_LOCATION before that.
 */
fun decidePresenceStrategy(
    sdkInt: Int,
    companionAvailable: Boolean,
    associated: Boolean,
    hasScanPermission: Boolean
): PresenceStrategy = when {
    sdkInt >= Build.VERSION_CODES.S && companionAvailable && associated -> PresenceStrategy.COMPANION
    sdkInt >= Build.VERSION_CODES.O && hasScanPermission -> PresenceStrategy.PENDING_INTENT_SCAN
    else -> PresenceStrategy.NONE
}
