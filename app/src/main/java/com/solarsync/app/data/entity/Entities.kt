package com.solarsync.app.data.entity

import androidx.room.Entity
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
    val lastUpdated: Long
)
