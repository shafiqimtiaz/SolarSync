package com.solarsync.app.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.solarsync.app.data.entity.WorkoutEntity
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Writes a workout track into the cache folder and shares it as a .gpx file. */
object GpxExporter {

    private val FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    fun write(context: Context, workout: WorkoutEntity, gpx: String): File {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val stamp = FILE_TIME.format(
            Instant.ofEpochMilli(workout.startTime).atZone(ZoneId.systemDefault())
        )
        val safeName = workout.sportName.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "workout" }
        val file = File(dir, "solarsync-$safeName-$stamp.gpx")
        file.writeText(gpx)
        return file
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "SolarSync workout")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export GPX").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
