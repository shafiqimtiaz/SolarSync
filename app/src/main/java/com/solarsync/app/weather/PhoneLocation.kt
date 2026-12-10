package com.solarsync.app.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The phone's last known position, for weather when no city is set. Never asks for a new fix. */
object PhoneLocation {
    data class Place(val latitude: Double, val longitude: Double, val name: String)

    fun hasPermission(context: Context): Boolean =
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    @Suppress("DEPRECATION")
    suspend fun lastKnown(context: Context): Place? = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext null
        val manager = context.getSystemService(LocationManager::class.java) ?: return@withContext null
        val location = try {
            manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        } catch (_: SecurityException) {
            null
        } ?: return@withContext null
        val name = runCatching {
            Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()?.locality
        }.getOrNull().orEmpty()
        Place(location.latitude, location.longitude, name)
    }
}
