package com.solarsync.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.solarsync.app.data.dao.*
import com.solarsync.app.data.entity.*

@Database(
    entities = [
        HeartRateEntity::class,
        StepEntity::class,
        BatteryEntity::class,
        DailySummaryEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SolarSyncDatabase : RoomDatabase() {
    abstract fun heartRateDao(): HeartRateDao
    abstract fun stepDao(): StepDao
    abstract fun batteryDao(): BatteryDao
    abstract fun dailySummaryDao(): DailySummaryDao
}
