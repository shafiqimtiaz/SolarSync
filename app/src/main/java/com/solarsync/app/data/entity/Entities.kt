package com.solarsync.app.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "heart_rate", primaryKeys = ["timestamp"])
data class HeartRateEntity(
    val timestamp: Long,
    val bpm: Int,
    val source: Int // 0 = live, 1 = history
)

@Entity(tableName = "steps", primaryKeys = ["timestamp"])
data class StepEntity(
    val timestamp: Long,
    val steps: Int,
    val runSteps: Int,
    val walkSteps: Int,
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int
)

@Entity(tableName = "battery", primaryKeys = ["timestamp"])
data class BatteryEntity(
    val timestamp: Long,
    val percent: Int
)

@Entity(tableName = "daily_summary")
data class DailySummaryEntity(
    @PrimaryKey val date: String, // yyyy-MM-dd
    val totalSteps: Int,
    val avgHeartRate: Float,
    val maxHeartRate: Int,
    val minHeartRate: Int,
    val activeMinutes: Int,
    val lastUpdated: Long,
    @ColumnInfo(defaultValue = "0") val restingHeartRate: Int = 0
)

/** Per-minute new-step increments (0x09 packets). */
@Entity(tableName = "minute_steps", primaryKeys = ["timestamp"])
data class MinuteStepEntity(
    val timestamp: Long,
    val steps: Int
)

/** Every received BLE packet, kept 14 days; decoded=false means no parser matched. */
@Entity(tableName = "raw_packets", indices = [Index("timestamp")])
data class RawPacketEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val characteristic: String,
    val hex: String,
    val decoded: Boolean
)

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long?,
    val sportKind: Int,
    val sportName: String
)

/** A local automation rule. Condition and action are stored by name, so an enum may grow safely. */
@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val enabled: Boolean = true,
    val conditionKind: String,
    val threshold: Int,
    val durationSec: Int,
    val actionKind: String,
    val actionText: String = "",
    val cooldownMin: Int,
    val lastFiredAt: Long = 0
)

/** One GPS fix of a phone-recorded workout. */
@Entity(tableName = "track_points", indices = [Index("workoutId")])
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val timestamp: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double? = null,
    val accuracy: Float? = null
)

/** LS05-1 live-steps cumulative total for one date (0x09 frame). PK is the date. */
@Entity(tableName = "live_steps")
data class LiveStepsEntity(
    @PrimaryKey val date: String, // yyyy-MM-dd
    val walkSteps: Int,
    val runSteps: Int,
    val totalSteps: Int,
    val updatedAt: Long
)

/**
 * One raw LS05-1 sleep frame (0x1D header / 0x1E record). The layout is NOT decoded
 * yet — stored so a future decode (or a fresh HCI capture with ACL data) can use the
 * bytes. The Sleep screen shows these as "captured, not yet decoded", never as stages.
 */
@Entity(tableName = "sleep_frames", indices = [Index("timestamp")])
data class SleepFrameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val kind: String, // SLEEP_HEADER or SLEEP_RECORD
    val hex: String
)
