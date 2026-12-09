package com.solarsync.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Reconnects to the saved watch after a reboot (unless the user turned auto-connect off). */
class BootReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface BootEntryPoint {
        fun repository(): SensorRepository
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        EntryPointAccessors.fromApplication(context.applicationContext, BootEntryPoint::class.java)
            .repository()
            .autoConnectIfNeeded() // checks saved device, the auto_connect pref and Bluetooth permission
    }
}
