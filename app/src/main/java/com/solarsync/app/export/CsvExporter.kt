package com.solarsync.app.export

import com.solarsync.app.data.dao.BatteryDao
import com.solarsync.app.data.dao.DailySummaryDao
import com.solarsync.app.data.dao.HeartRateDao
import com.solarsync.app.data.dao.MinuteStepDao
import com.solarsync.app.data.dao.SleepFrameDao
import com.solarsync.app.data.dao.StepDao
import com.solarsync.app.data.dao.WorkoutDao
import com.solarsync.app.domain.SleepDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Quotes a CSV field if it holds a comma, quote or line break. */
fun csvField(value: String): String =
    if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

fun csvLine(vararg fields: Any?): String = fields.joinToString(",") { csvField(it?.toString().orEmpty()) }

/**
 * Calls [action] for every row of a table keyed by a unique timestamp, reading [pageSize] rows at a time
 * with [page] (rows after a timestamp, oldest first), so a long history is never loaded whole.
 */
internal suspend fun <T> forEachRowInPages(
    pageSize: Int,
    timestamp: (T) -> Long,
    page: suspend (afterTs: Long, limit: Int) -> List<T>,
    action: (T) -> Unit
) {
    var after = Long.MIN_VALUE
    while (true) {
        val rows = page(after, pageSize)
        rows.forEach(action)
        if (rows.size < pageSize) return
        after = timestamp(rows.last())
    }
}

/** Writes everything stored from the watch as CSV files inside one zip, in the app's cache folder. */
@Singleton
class CsvExporter @Inject constructor(
    private val stepDao: StepDao,
    private val minuteStepDao: MinuteStepDao,
    private val heartRateDao: HeartRateDao,
    private val dailySummaryDao: DailySummaryDao,
    private val workoutDao: WorkoutDao,
    private val batteryDao: BatteryDao,
    private val sleepFrameDao: SleepFrameDao
) {
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private fun time(ms: Long?): String =
        ms?.let { timeFormat.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }.orEmpty()

    /**
     * Returns the zip file. Older exports in [cacheDir]/export are removed. Everything (queries, formatting,
     * zipping) runs on the IO dispatcher, whatever dispatcher the caller is on.
     */
    suspend fun export(cacheDir: File): File = withContext(Dispatchers.IO) {
        val dir = File(cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val zip = File(dir, "solarsync-export-${LocalDate.now()}.zip")
        try {
            ZipOutputStream(zip.outputStream().buffered()).use { out ->
                writeEntry(out, "steps_hourly.csv", csvLine("hour_start", "steps", "run_steps", "walk_steps")) { line ->
                    forEachRowInPages(PAGE_SIZE, { it.timestamp }, stepDao::getPage) {
                        line(csvLine(time(it.timestamp), it.steps, it.runSteps, it.walkSteps))
                    }
                }
                writeEntry(out, "steps_per_minute.csv", csvLine("minute", "steps")) { line ->
                    forEachRowInPages(PAGE_SIZE, { it.timestamp }, minuteStepDao::getPage) { line(csvLine(time(it.timestamp), it.steps)) }
                }
                writeEntry(out, "heart_rate.csv", csvLine("time", "bpm", "source")) { line ->
                    forEachRowInPages(PAGE_SIZE, { it.timestamp }, heartRateDao::getPage) {
                        line(csvLine(time(it.timestamp), it.bpm, if (it.source == 0) "live" else "history"))
                    }
                }
                writeEntry(out, "battery.csv", csvLine("time", "percent")) { line ->
                    forEachRowInPages(PAGE_SIZE, { it.timestamp }, batteryDao::getPage) { line(csvLine(time(it.timestamp), it.percent)) }
                }
                writeEntry(out, "daily_summaries.csv",
                    csvLine("date", "steps", "active_minutes", "avg_hr", "min_hr", "max_hr", "resting_hr")) { line ->
                    dailySummaryDao.getAll().forEach {
                        line(csvLine(it.date, it.totalSteps, it.activeMinutes, "%.1f".format(Locale.US, it.avgHeartRate), it.minHeartRate, it.maxHeartRate, it.restingHeartRate))
                    }
                }
                writeEntry(out, "sleep_nights.csv",
                    csvLine("date", "start", "end", "deep_min", "light_min", "rem_min", "awake_min")) { line ->
                    SleepDecoder.decodeNights(sleepFrameDao.getSinceOnce(0)).forEach {
                        line(csvLine(it.date, time(it.startMs), time(it.endMs), it.deepMin, it.lightMin, it.remMin, it.awakeMin))
                    }
                }
                writeEntry(out, "workouts.csv", csvLine("sport", "start", "end")) { line ->
                    workoutDao.getAll().forEach { line(csvLine(it.sportName, time(it.startTime), time(it.endTime))) }
                }
            }
        } catch (e: Exception) {
            zip.delete() // never leave a half-written archive to be shared
            throw e
        }
        zip
    }

    /** One CSV file in the zip, written line by line so a large history is never held as one big string. */
    private suspend fun writeEntry(out: ZipOutputStream, name: String, header: String, lines: suspend (line: (String) -> Unit) -> Unit) {
        out.putNextEntry(ZipEntry(name))
        val writer = out.bufferedWriter(Charsets.UTF_8)
        writer.write(header)
        writer.write("\n")
        lines {
            writer.write(it)
            writer.write("\n")
        }
        writer.flush() // flush the writer, not close: the zip stream stays open for the next entry
        out.closeEntry()
    }

    private companion object {
        const val PAGE_SIZE = 5_000
    }
}
