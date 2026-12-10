package com.solarsync.app.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Pushes what SolarSync already stores into Health Connect. Nothing is read back. */
@Singleton
class HealthSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SensorRepository,
    private val settings: SettingsRepository,
    private val sleep: SleepHealthSource
) {

    data class Status(
        val available: Boolean = false,
        val granted: Boolean = false,
        val enabled: Boolean = false,
        val lastSyncAt: Long? = null
    )

    data class Result(val ok: Boolean, val records: Int, val message: String)

    /** Write-only: SolarSync never reads another app's health data. */
    val permissions: Set<String> = setOf(
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class)
    )

    fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private fun client(): HealthConnectClient? = if (isAvailable()) HealthConnectClient.getOrCreate(context) else null

    suspend fun status(): Status {
        val client = client() ?: return Status(available = false, enabled = settings.healthConnectEnabled.value)
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        return Status(
            available = true,
            granted = granted.containsAll(permissions),
            enabled = settings.healthConnectEnabled.value,
            lastSyncAt = settings.healthLastSyncAt.value.takeIf { it > 0 }
        )
    }

    /**
     * Writes the last [days] of heart rate, daily steps and sleep as one batch job.
     * Records that already exist are replaced by Health Connect's own de-duplication.
     */
    suspend fun sync(days: Int = 7): Result {
        val client = client() ?: return Result(false, 0, "Health Connect is not installed on this phone.")
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (!granted.containsAll(permissions)) {
            return Result(false, 0, "Allow SolarSync to write in Health Connect first.")
        }

        val zone = ZoneId.systemDefault()
        val end = System.currentTimeMillis()
        val start = end - days * DAY_MS
        val device = Device(manufacturer = "Haylou", model = "Solar LS05", type = Device.TYPE_WATCH)

        val records = mutableListOf<Record>()

        repository.heartRatesBetween(start, end).forEach { point ->
            val offset = zone.rules.getOffset(Instant.ofEpochMilli(point.timestamp))
            val time = Instant.ofEpochMilli(point.timestamp)
            records += HeartRateRecord(
                metadata = metadata(HealthRecordIds.heartRate(point.timestamp), device),
                startTime = time,
                startZoneOffset = offset,
                endTime = time,
                endZoneOffset = offset,
                samples = listOf(HeartRateRecord.Sample(time = time, beatsPerMinute = point.bpm.toLong()))
            )
        }

        val byDay = repository.minuteStepsBetween(start, end)
            .filter { it.steps > 0 }
            .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
        byDay.forEach { (day, points) ->
            val dayStart = day.atStartOfDay(zone).toInstant()
            val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant()
            val from = maxOf(dayStart.toEpochMilli(), start)
            val to = minOf(dayEnd.toEpochMilli(), end)
            if (to <= from) return@forEach
            records += StepsRecord(
                metadata = metadata(HealthRecordIds.steps(day.toString()), device),
                startTime = Instant.ofEpochMilli(from),
                startZoneOffset = zone.rules.getOffset(Instant.ofEpochMilli(from)),
                endTime = Instant.ofEpochMilli(to),
                endZoneOffset = zone.rules.getOffset(Instant.ofEpochMilli(to)),
                count = points.sumOf { it.steps }.toLong()
            )
        }

        sleep.sessions(start, end).forEach { session ->
            if (session.endMs <= session.startMs) return@forEach
            val begin = Instant.ofEpochMilli(session.startMs)
            val finish = Instant.ofEpochMilli(session.endMs)
            records += SleepSessionRecord(
                metadata = metadata(HealthRecordIds.sleep(session.startMs), device),
                startTime = begin,
                startZoneOffset = zone.rules.getOffset(begin),
                endTime = finish,
                endZoneOffset = zone.rules.getOffset(finish),
                stages = session.stages.map { span ->
                    SleepSessionRecord.Stage(
                        Instant.ofEpochMilli(span.startMs),
                        Instant.ofEpochMilli(span.endMs),
                        when (span.stage) {
                            SleepStage.DEEP -> SleepSessionRecord.STAGE_TYPE_DEEP
                            SleepStage.LIGHT -> SleepSessionRecord.STAGE_TYPE_LIGHT
                            SleepStage.REM -> SleepSessionRecord.STAGE_TYPE_REM
                            SleepStage.AWAKE -> SleepSessionRecord.STAGE_TYPE_AWAKE
                        }
                    )
                }
            )
        }

        if (records.isEmpty()) {
            settings.setHealthLastSyncAt(System.currentTimeMillis())
            return Result(true, 0, "Nothing new to send.")
        }

        return try {
            records.chunked(BATCH).forEach { client.insertRecords(it) }
            settings.setHealthLastSyncAt(System.currentTimeMillis())
            Result(true, records.size, "Sent ${records.size} records.")
        } catch (e: Exception) {
            Result(false, 0, "Health Connect refused the data (${e.javaClass.simpleName}).")
        }
    }

    /**
     * A fixed client record id makes [HealthConnectClient.insertRecords] replace the earlier record
     * with the same id. Without it, every sync would add the same data again.
     */
    private fun metadata(clientRecordId: String, device: Device): Metadata =
        Metadata.autoRecorded(device = device, clientRecordId = clientRecordId, clientRecordVersion = 1)

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val BATCH = 500
    }
}
