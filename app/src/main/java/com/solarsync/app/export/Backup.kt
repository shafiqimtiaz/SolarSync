package com.solarsync.app.export

import androidx.room.withTransaction
import com.solarsync.app.data.SolarSyncDatabase
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.MinuteStepEntity
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.data.entity.TrackPointEntity
import com.solarsync.app.data.entity.WorkoutEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A full copy of the watch data as one zip of tab-separated files, and the way back. The watch can't be read
 * back, so this is the only way to move history to a new phone. Restore merges: rows already here stay.
 */
@Singleton
class Backup @Inject constructor(private val db: SolarSyncDatabase) {

    suspend fun write(cacheDir: File): File = withContext(Dispatchers.IO) {
        val dir = File(cacheDir, "backup").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val zip = File(dir, "solarsync-backup-${LocalDate.now()}.zip")
        try {
            ZipOutputStream(zip.outputStream().buffered()).use { out ->
                entry(out, VERSION_ENTRY) { it("$MAGIC\t$VERSION") }
                entry(out, STEPS) { line ->
                    forEachRowInPages(PAGE, { it.timestamp }, db.stepDao()::getPage) {
                        line(row(it.timestamp, it.steps, it.runSteps, it.walkSteps, it.year, it.month, it.day, it.hour, it.minute))
                    }
                }
                entry(out, MINUTES) { line ->
                    forEachRowInPages(PAGE, { it.timestamp }, db.minuteStepDao()::getPage) { line(row(it.timestamp, it.steps)) }
                }
                entry(out, HEART) { line ->
                    forEachRowInPages(PAGE, { it.timestamp }, db.heartRateDao()::getPage) { line(row(it.timestamp, it.bpm, it.source)) }
                }
                entry(out, BATTERY) { line ->
                    forEachRowInPages(PAGE, { it.timestamp }, db.batteryDao()::getPage) { line(row(it.timestamp, it.percent)) }
                }
                entry(out, DAILY) { line ->
                    db.dailySummaryDao().getAll().forEach {
                        line(row(it.date, it.totalSteps, it.avgHeartRate, it.maxHeartRate, it.minHeartRate, it.activeMinutes, it.lastUpdated, it.restingHeartRate))
                    }
                }
                entry(out, SLEEP) { line ->
                    db.sleepFrameDao().getSinceOnce(Long.MIN_VALUE).forEach { line(row(it.timestamp, it.kind, it.hex)) }
                }
                val workouts = db.workoutDao().getAll()
                entry(out, WORKOUTS) { line ->
                    workouts.forEach { line(row(it.startTime, it.endTime ?: "", it.sportKind, it.sportName)) }
                }
                // Track points name their workout by its start and kind, since ids differ between phones.
                val byId = workouts.associateBy { it.id }
                entry(out, TRACKS) { line ->
                    db.trackDao().getAll().forEach { p ->
                        val w = byId[p.workoutId] ?: return@forEach
                        line(row(w.startTime, w.sportKind, p.timestamp, p.lat, p.lon, p.altitude ?: "", p.accuracy ?: ""))
                    }
                }
            }
        } catch (e: Exception) {
            zip.delete()
            throw e
        }
        zip
    }

    /** Adds the rows of a backup to this phone's data; returns how many rows were read. */
    suspend fun restore(input: InputStream): Int = withContext(Dispatchers.IO) {
        var rows = 0
        db.withTransaction {
            var versionSeen = false
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val lines = zip.bufferedReader(Charsets.UTF_8).lineSequence().filter { it.isNotEmpty() }.map { it.split('\t') }
                    if (e.name == VERSION_ENTRY) {
                        val v = lines.firstOrNull()
                        require(v != null && v[0] == MAGIC && (v.getOrNull(1)?.toIntOrNull() ?: 0) <= VERSION) { "Not a SolarSync backup" }
                        versionSeen = true
                        continue
                    }
                    require(versionSeen) { "Not a SolarSync backup" }
                    rows += restoreEntry(e.name, lines)
                }
            }
            require(versionSeen) { "Not a SolarSync backup" }
        }
        rows
    }

    private suspend fun restoreEntry(name: String, lines: Sequence<List<String>>): Int {
        var n = 0
        when (name) {
            STEPS -> lines.chunked(PAGE).forEach { c ->
                db.stepDao().insertAll(c.map { StepEntity(it[0].toLong(), it[1].toInt(), it[2].toInt(), it[3].toInt(), it[4].toInt(), it[5].toInt(), it[6].toInt(), it[7].toInt(), it[8].toInt()) })
                n += c.size
            }
            MINUTES -> lines.chunked(PAGE).forEach { c ->
                db.minuteStepDao().insertAll(c.map { MinuteStepEntity(it[0].toLong(), it[1].toInt()) }); n += c.size
            }
            HEART -> lines.chunked(PAGE).forEach { c ->
                db.heartRateDao().insertAll(c.map { HeartRateEntity(it[0].toLong(), it[1].toInt(), it[2].toInt()) }); n += c.size
            }
            BATTERY -> lines.chunked(PAGE).forEach { c ->
                db.batteryDao().insertAll(c.map { BatteryEntity(it[0].toLong(), it[1].toInt()) }); n += c.size
            }
            DAILY -> lines.forEach {
                db.dailySummaryDao().upsert(
                    DailySummaryEntity(it[0], it[1].toInt(), it[2].toFloat(), it[3].toInt(), it[4].toInt(), it[5].toInt(), it[6].toLong(), it[7].toInt())
                )
                n++
            }
            SLEEP -> lines.forEach {
                val ts = it[0].toLong()
                if (db.sleepFrameDao().countSame(ts, it[2]) == 0) db.sleepFrameDao().insert(SleepFrameEntity(timestamp = ts, kind = it[1], hex = it[2]))
                n++
            }
            WORKOUTS -> lines.forEach {
                val start = it[0].toLong()
                val kind = it[2].toInt()
                if (db.workoutDao().findByStart(start, kind) == null) {
                    db.workoutDao().insert(WorkoutEntity(startTime = start, endTime = it[1].toLongOrNull(), sportKind = kind, sportName = it[3]))
                }
                n++
            }
            TRACKS -> {
                val ids = HashMap<Pair<Long, Int>, Long?>()
                val havePoints = HashMap<Long, Boolean>()
                lines.chunked(PAGE).forEach { c ->
                    val points = c.mapNotNull {
                        val key = it[0].toLong() to it[1].toInt()
                        val id = ids.getOrPut(key) { db.workoutDao().findByStart(key.first, key.second)?.id } ?: return@mapNotNull null
                        // A workout that already has a track keeps it; restoring twice must not double it.
                        if (havePoints.getOrPut(id) { db.trackDao().countFor(id) > 0 }) return@mapNotNull null
                        TrackPointEntity(
                            workoutId = id, timestamp = it[2].toLong(), lat = it[3].toDouble(), lon = it[4].toDouble(),
                            altitude = it[5].toDoubleOrNull(), accuracy = it[6].toFloatOrNull()
                        )
                    }
                    db.trackDao().insertAll(points)
                    n += c.size
                }
            }
        }
        return n
    }

    private suspend fun entry(out: ZipOutputStream, name: String, lines: suspend (line: (String) -> Unit) -> Unit) {
        out.putNextEntry(ZipEntry(name))
        val writer = out.bufferedWriter(Charsets.UTF_8)
        lines {
            writer.write(it)
            writer.write("\n")
        }
        writer.flush()
        out.closeEntry()
    }

    private fun row(vararg fields: Any): String =
        fields.joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ') }

    private companion object {
        const val MAGIC = "solarsync-backup"
        const val VERSION = 1
        const val VERSION_ENTRY = "backup.txt"
        const val STEPS = "steps.tsv"
        const val MINUTES = "minute_steps.tsv"
        const val HEART = "heart_rate.tsv"
        const val BATTERY = "battery.tsv"
        const val DAILY = "daily_summary.tsv"
        const val SLEEP = "sleep_frames.tsv"
        const val WORKOUTS = "workouts.tsv"
        const val TRACKS = "track_points.tsv"
        const val PAGE = 1_000
    }
}
