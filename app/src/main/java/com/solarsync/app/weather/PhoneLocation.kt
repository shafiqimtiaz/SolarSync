package com.solarsync.app.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The phone's position, for weather when no city is set: the last known fix, or a fresh one
 * (Android 11+) when that is missing or over an hour old.
 */
object PhoneLocation {
    data class Place(val latitude: Double, val longitude: Double, val name: String)

    private const val MAX_AGE_MS = 60 * 60_000L
    private const val FIX_TIMEOUT_MS = 20_000L

    fun hasPermission(context: Context): Boolean =
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    @Suppress("DEPRECATION")
    suspend fun lastKnown(context: Context): Place? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val known = try {
            manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        } catch (_: SecurityException) {
            null
        }
        val fresh = known?.takeIf { System.currentTimeMillis() - it.time <= MAX_AGE_MS }
        val location = fresh ?: currentFix(manager) ?: known ?: return null
        val name = withContext(Dispatchers.IO) {
            runCatching {
                Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()?.locality
            }.getOrNull().orEmpty()
        }
        return Place(location.latitude, location.longitude, name)
    }

    private suspend fun currentFix(manager: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        return withTimeoutOrNull(FIX_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    manager.getCurrentLocation(provider, signal, Runnable::run) { cont.resume(it) }
                } catch (_: SecurityException) {
                    cont.resume(null)
                }
            }
        }
    }
}
