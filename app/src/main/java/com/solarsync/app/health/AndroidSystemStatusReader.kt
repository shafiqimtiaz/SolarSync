package com.solarsync.app.health

import android.Manifest
import android.app.AlarmManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the real phone state. Binder calls, so call from a background thread. */
@Singleton
class AndroidSystemStatusReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val companion: CompanionAssociations
) : SystemStatusReader {

    override val manufacturer: String get() = Build.MANUFACTURER.orEmpty()

    override fun companionAvailable() = companion.isAvailable()

    override fun isCompanionAssociated(address: String) = companion.isAssociated(address)

    override fun isBonded(address: String): Boolean = try {
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        isValidAddress(address) && adapter?.getRemoteDevice(address)?.bondState == BluetoothDevice.BOND_BONDED
    } catch (e: SecurityException) {
        false // BLUETOOTH_CONNECT missing: the Nearby devices row says so
    }

    override fun isIgnoringBatteryOptimizations(): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)

    override fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    override fun hasNearbyPermission(): Boolean = nearbyPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun areNotificationsEnabled() = NotificationManagerCompat.from(context).areNotificationsEnabled()

    override fun hasNotificationAccess() = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    override fun installedOtherWatchApps(): List<String> = AutostartHelp.otherWatchApps.filter {
        try {
            context.packageManager.getPackageInfo(it, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }
}

/** Bluetooth scan and connect on Android 12+; location before that (scanning needs it). */
fun nearbyPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
