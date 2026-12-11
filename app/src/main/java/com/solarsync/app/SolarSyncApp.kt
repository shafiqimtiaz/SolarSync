package com.solarsync.app

import android.app.Application
import android.content.Context
import android.os.StrictMode
import dagger.hilt.android.HiltAndroidApp
import kotlin.concurrent.thread

@HiltAndroidApp
class SolarSyncApp : Application() {

    override fun onCreate() {
        if (BuildConfig.DEBUG) enableStrictMode()
        super.onCreate()
        warmUpPreferences(this)
    }

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .penaltyLog()
                .build()
        )
    }

    private companion object {
        /**
         * SharedPreferences files are parsed on first use and the first read blocks until that finishes.
         * Starting the parse here, off the main thread, means the settings singletons built a moment later
         * on the main thread (during the first injection) find the files already loaded.
         */
        fun warmUpPreferences(context: Context) {
            thread(name = "prefs-warmup", isDaemon = true) {
                listOf("solarsync_settings", "solarsync_secrets", "solarsync_prefs").forEach {
                    runCatching { context.getSharedPreferences(it, Context.MODE_PRIVATE).all }
                }
            }
        }
    }
}
