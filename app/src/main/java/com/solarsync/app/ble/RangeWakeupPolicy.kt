package com.solarsync.app.ble

/**
 * When the range wake-up scan should run. A plain object so the rules are unit-tested without Android.
 *
 * The scan is a cheap fallback for phones where Android's companion association is missing or refused:
 * it wakes the app when the saved watch advertises, and it must stop as soon as there is a link.
 */
object RangeWakeupPolicy {

    /** Android drops a pending-intent scan after a while; re-arm once it is older than this. */
    const val ARM_LIFETIME_MS = 15L * 60 * 1000

    fun shouldScan(
        hasWatch: Boolean,
        connected: Boolean,
        userDisconnected: Boolean,
        mayScan: Boolean
    ): Boolean = hasWatch && !connected && !userDisconnected && mayScan

    /** True when the scan is not running for [address], or has been running too long and may be dead. */
    fun needsRearm(armedAddress: String?, address: String, armedAtMs: Long, nowMs: Long): Boolean =
        armedAddress == null ||
            !armedAddress.equals(address, ignoreCase = true) ||
            nowMs - armedAtMs >= ARM_LIFETIME_MS
}
