package com.solarsync.app.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app with a launcher icon. The icon itself is loaded lazily, see [AppIconCache]. */
data class AppEntry(val packageName: String, val label: String)

/** Apps with a launcher icon, A to Z, without SolarSync itself. Queries the package manager: call off the main thread. */
fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }
    return resolved
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

/** Small launcher icons (decoded at the size they are shown), kept in memory up to about 6 MB. */
object AppIconCache {
    private const val MAX_BYTES = 6 * 1024 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
    }

    fun peek(packageName: String): ImageBitmap? = cache.get(packageName)

    /** Decodes the icon on the IO dispatcher at [sizePx] x [sizePx]; null if the app has no usable icon. */
    suspend fun load(context: Context, packageName: String, sizePx: Int): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
            } catch (e: PackageManager.NameNotFoundException) {
                null // uninstalled since the list was built
            } catch (e: RuntimeException) {
                null // broken icon resource
            }
        }
        if (bitmap != null) cache.put(packageName, bitmap)
        return bitmap
    }
}
