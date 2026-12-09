package com.solarsync.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.solarsync.app.data.dao.*
import com.solarsync.app.data.entity.*

@Database(
    entities = [
        HeartRateEntity::class,
        StepEntity::class,
        BatteryEntity::class,
        DailySummaryEntity::class,
        MinuteStepEntity::class,
        RawPacketEntity::class,
        WorkoutEntity::class,
        LiveStepsEntity::class,
        SleepFrameEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class SolarSyncDatabase : RoomDatabase() {
    abstract fun heartRateDao(): HeartRateDao
    abstract fun stepDao(): StepDao
    abstract fun batteryDao(): BatteryDao
    abstract fun dailySummaryDao(): DailySummaryDao
    abstract fun minuteStepDao(): MinuteStepDao
    abstract fun rawPacketDao(): RawPacketDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun liveStepsDao(): LiveStepsDao
    abstract fun sleepFrameDao(): SleepFrameDao

    companion object {
        /**
         * v2: minute_steps, raw_packets, workouts, daily_summary.restingHeartRate.
         * Before v2, per-minute increments were (wrongly) stored in `steps` with a non-zero minute; move them.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `minute_steps` (`timestamp` INTEGER NOT NULL, `steps` INTEGER NOT NULL, PRIMARY KEY(`timestamp`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `raw_packets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `characteristic` TEXT NOT NULL, `hex` TEXT NOT NULL, `decoded` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_raw_packets_timestamp` ON `raw_packets` (`timestamp`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `workouts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startTime` INTEGER NOT NULL, `endTime` INTEGER, `sportKind` INTEGER NOT NULL, `sportName` TEXT NOT NULL)")
                db.execSQL("ALTER TABLE `daily_summary` ADD COLUMN `restingHeartRate` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("INSERT OR REPLACE INTO minute_steps (timestamp, steps) SELECT timestamp, steps FROM steps WHERE minute != 0")
                db.execSQL("DELETE FROM steps WHERE minute != 0")
            }
        }

        /**
         * v3: live_steps (LS05-1 0x09 cumulative totals) and sleep_frames (raw, undecoded
         * LS05-1 0x1D/0x1E frames). Pure additions; no existing data moves.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `live_steps` (`date` TEXT NOT NULL, `walkSteps` INTEGER NOT NULL, `runSteps` INTEGER NOT NULL, `totalSteps` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `sleep_frames` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, `hex` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sleep_frames_timestamp` ON `sleep_frames` (`timestamp`)")
            }
        }
    }
}
