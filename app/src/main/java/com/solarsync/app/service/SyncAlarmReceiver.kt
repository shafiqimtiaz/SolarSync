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

/** Receives the backup sync alarm from [SyncAlarm]. Not exported: only our own PendingIntent reaches it. */
class SyncAlarmReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SyncEntryPoint {
        fun repository(): SensorRepository
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val appContext = context.applicationContext
        // Building the singletons reads preferences from disk: do it off the main thread.
        thread(name = "sync-alarm") {
            try {
                EntryPointAccessors.fromApplication(appContext, SyncEntryPoint::class.java).repository().onSyncAlarm()
            } catch (e: Exception) {
                Log.w("SyncAlarmReceiver", "Alarm sync failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
