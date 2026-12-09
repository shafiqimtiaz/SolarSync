package com.solarsync.app.export

import com.solarsync.app.data.dao.DailySummaryDao
import com.solarsync.app.data.dao.HeartRateDao
import com.solarsync.app.data.dao.MinuteStepDao
import com.solarsync.app.data.dao.StepDao
import com.solarsync.app.data.dao.WorkoutDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Quotes a CSV field if it holds a comma, quote or line break. */
fun csvField(value: String): String =
    if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

fun csvLine(vararg fields: Any?): String = fields.joinToString(",") { csvField(it?.toString().orEmpty()) }

/** Writes everything stored from the watch as CSV files inside one zip, in the app's cache folder. */
@Singleton
class CsvExporter @Inject constructor(
    private val stepDao: StepDao,
    private val minuteStepDao: MinuteStepDao,
    private val heartRateDao: HeartRateDao,
    private val dailySummaryDao: DailySummaryDao,
    private val workoutDao: WorkoutDao
) {
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private fun time(ms: Long?): String =
        ms?.let { timeFormat.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }.orEmpty()

    /** Returns the zip file. Older exports in [cacheDir]/export are removed. */
    suspend fun export(cacheDir: File): File {
        val tables = buildTables()
        return withContext(Dispatchers.IO) {
            val dir = File(cacheDir, "export").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val zip = File(dir, "solarsync-export-${LocalDate.now()}.zip")
            ZipOutputStream(zip.outputStream().buffered()).use { out ->
                tables.forEach { (name, lines) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(lines.joinToString("\n", postfix = "\n").toByteArray())
                    out.closeEntry()
                }
            }
            zip
        }
    }

    private suspend fun buildTables(): List<Pair<String, List<String>>> = listOf(
        "steps_hourly.csv" to listOf(csvLine("hour_start", "steps", "run_steps", "walk_steps")) +
            stepDao.getAll().map { csvLine(time(it.timestamp), it.steps, it.runSteps, it.walkSteps) },
        "steps_per_minute.csv" to listOf(csvLine("minute", "steps")) +
            minuteStepDao.getAll().map { csvLine(time(it.timestamp), it.steps) },
        "heart_rate.csv" to listOf(csvLine("time", "bpm", "source")) +
            heartRateDao.getAll().map { csvLine(time(it.timestamp), it.bpm, if (it.source == 0) "live" else "history") },
        "daily_summaries.csv" to
            listOf(csvLine("date", "steps", "active_minutes", "avg_hr", "min_hr", "max_hr", "resting_hr")) +
            dailySummaryDao.getAll().map {
                csvLine(it.date, it.totalSteps, it.activeMinutes, "%.1f".format(java.util.Locale.US, it.avgHeartRate), it.minHeartRate, it.maxHeartRate, it.restingHeartRate)
            },
        "workouts.csv" to listOf(csvLine("sport", "start", "end")) +
            workoutDao.getAll().map { csvLine(it.sportName, time(it.startTime), time(it.endTime)) }
    )
}
