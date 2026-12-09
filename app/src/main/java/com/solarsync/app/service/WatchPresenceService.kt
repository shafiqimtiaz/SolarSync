package com.solarsync.app.service

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.util.Log
import androidx.annotation.RequiresApi
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Android binds this service when the associated watch comes in range, even if the app was closed.
 * That is allowed to start the foreground connection service, so we connect straight away.
 * Android 13+ calls the [AssociationInfo] overloads, older versions the address ones; both end in the same place.
 */
@RequiresApi(31)
@AndroidEntryPoint
class WatchPresenceService : CompanionDeviceService() {

    @Inject lateinit var repository: SensorRepository

    @Deprecated("Replaced by the AssociationInfo version on Android 13+")
    override fun onDeviceAppeared(address: String) = appeared(address)

    @Deprecated("Replaced by the AssociationInfo version on Android 13+")
    override fun onDeviceDisappeared(address: String) = disappeared(address)

    @RequiresApi(33)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) =
        appeared(associationInfo.deviceMacAddress?.toString())

    @RequiresApi(33)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) =
        disappeared(associationInfo.deviceMacAddress?.toString())

    private fun appeared(address: String?) {
        Log.i(TAG, "Watch in range: $address")
        repository.onWatchInRange(address)
    }

    /** Nothing to do: the reconnect loop notices the lost link and keeps trying. */
    private fun disappeared(address: String?) {
        Log.i(TAG, "Watch out of range: $address")
    }

    private companion object {
        const val TAG = "WatchPresenceService"
    }
}
