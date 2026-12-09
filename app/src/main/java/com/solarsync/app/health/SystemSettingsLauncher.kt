package com.solarsync.app.health

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log

/** Opens the system screens the health rows point to. Each returns false if nothing could be opened. */
object SystemSettingsLauncher {
    private const val TAG = "SystemSettingsLauncher"

    private fun Context.packageUri() = Uri.parse("package:$packageName")

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to open ${intent.action}", e)
        false
    }

    fun appDetails(context: Context, packageName: String = context.packageName) =
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    fun notificationSettings(context: Context) =
        start(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) ||
            appDetails(context)

    fun notificationAccess(context: Context) =
        start(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    // Companion-device apps may ask for this exemption; the manifest explains why.
    @SuppressLint("BatteryLife")
    fun batteryOptimization(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, context.packageUri())) ||
            start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) ||
            appDetails(context)

    fun exactAlarms(context: Context): Boolean =
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            start(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri()))) ||
            appDetails(context)

    fun url(context: Context, url: String) = start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    /** The phone maker's background-start screen if this phone has one, else SolarSync's App info page. */
    fun autostart(context: Context, brand: AutostartBrand?): Boolean {
        brand?.components?.forEach { spec ->
            val intent = Intent().setComponent(ComponentName(spec.substringBefore('/'), spec.substringAfter('/')))
            if (context.packageManager.resolveActivity(intent, 0) != null && start(context, intent)) return true
        }
        return appDetails(context)
    }
}
