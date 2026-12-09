package com.solarsync.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlin.concurrent.thread

/**
 * Reconnects to the saved watch after a reboot (unless the user turned auto-connect off).
 * Not exported: BOOT_COMPLETED is a system broadcast and still reaches it. Missing permissions are
 * handled inside autoConnectIfNeeded; anything else is logged so a broken boot can never crash the app.
 */
class BootReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface BootEntryPoint {
        fun repository(): SensorRepository
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val appContext = context.applicationContext
        // Building the singletons reads preferences from disk: do it off the main thread.
        thread(name = "boot-autoconnect") {
            try {
                EntryPointAccessors.fromApplication(appContext, BootEntryPoint::class.java)
                    .repository()
                    .autoConnectIfNeeded() // checks saved device, the auto_connect pref and Bluetooth permission
            } catch (e: Exception) {
                Log.w("BootReceiver", "Auto-connect after boot failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
