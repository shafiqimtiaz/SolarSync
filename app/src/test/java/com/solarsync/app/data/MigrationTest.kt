package com.solarsync.app.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Room 1 -> 2 -> 3 -> 4. The v1 schema file (schemas/1.json) was never exported, so the v1 database is created by hand
 * from the entity definitions of commit 5c1aa99 (the last version-1 commit) through the plain SupportSQLite API.
 * Opening it with the real Room database then runs every migration and Room's own schema validation against v4.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val name = "migration-test.db"

    @Before
    fun createVersion1() {
        context.deleteDatabase(name)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `heart_rate` (`timestamp` INTEGER NOT NULL, `bpm` INTEGER NOT NULL, `source` INTEGER NOT NULL, PRIMARY KEY(`timestamp`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `steps` (`timestamp` INTEGER NOT NULL, `steps` INTEGER NOT NULL, `runSteps` INTEGER NOT NULL, `walkSteps` INTEGER NOT NULL, `year` INTEGER NOT NULL, `month` INTEGER NOT NULL, `day` INTEGER NOT NULL, `hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, PRIMARY KEY(`timestamp`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `battery` (`timestamp` INTEGER NOT NULL, `percent` INTEGER NOT NULL, PRIMARY KEY(`timestamp`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_summary` (`date` TEXT NOT NULL, `totalSteps` INTEGER NOT NULL, `avgHeartRate` REAL NOT NULL, `maxHeartRate` INTEGER NOT NULL, `minHeartRate` INTEGER NOT NULL, `activeMinutes` INTEGER NOT NULL, `lastUpdated` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.use { db ->
            db.execSQL("INSERT INTO heart_rate VALUES (1000, 72, 1)")
            db.execSQL("INSERT INTO battery VALUES (1000, 88)")
            db.execSQL("INSERT INTO daily_summary VALUES ('2026-12-08', 9000, 70.5, 130, 50, 40, 5)")
            // an hourly row (minute 0) and two per-minute increments that v1 stored in the wrong table
            db.execSQL("INSERT INTO steps VALUES (3600000, 500, 50, 450, 2026, 12, 8, 1, 0)")
            db.execSQL("INSERT INTO steps VALUES (3660000, 12, 0, 12, 2026, 12, 8, 1, 1)")
            db.execSQL("INSERT INTO steps VALUES (3720000, 15, 0, 15, 2026, 12, 8, 1, 2)")
        }
        helper.close()
    }

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    private fun open(): SolarSyncDatabase =
        Room.databaseBuilder(context, SolarSyncDatabase::class.java, name)
            .addMigrations(
                SolarSyncDatabase.MIGRATION_1_2,
                SolarSyncDatabase.MIGRATION_2_3,
                SolarSyncDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

    private fun SolarSyncDatabase.count(sql: String): Int =
        openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun migratesAndKeepsExistingData() {
        val db = open()
        try {
            assertEquals(1, db.count("SELECT COUNT(*) FROM heart_rate"))
            assertEquals(1, db.count("SELECT COUNT(*) FROM battery"))
            assertEquals(9000, db.count("SELECT totalSteps FROM daily_summary WHERE date = '2026-12-08'"))
        } finally {
            db.close()
        }
    }

    @Test
    fun addsNewTablesAndColumn() {
        val db = open()
        try {
            assertEquals(0, db.count("SELECT COUNT(*) FROM workouts"))
            assertEquals(0, db.count("SELECT COUNT(*) FROM raw_packets"))
            assertEquals(0, db.count("SELECT restingHeartRate FROM daily_summary WHERE date = '2026-12-08'"))
            assertEquals(0, db.count("SELECT COUNT(*) FROM rules"))
            assertEquals(0, db.count("SELECT COUNT(*) FROM track_points"))
        } finally {
            db.close()
        }
    }

    @Test
    fun movesPerMinuteRowsOutOfSteps() {
        val db = open()
        try {
            assertEquals(1, db.count("SELECT COUNT(*) FROM steps"))
            assertEquals(2, db.count("SELECT COUNT(*) FROM minute_steps"))
            assertEquals(27, db.count("SELECT SUM(steps) FROM minute_steps"))
        } finally {
            db.close()
        }
    }

    @Test
    fun daoWorksAfterMigration() = runBlocking {
        val db = open()
        try {
            db.rawPacketDao().let { dao ->
                dao.insertAll(listOf(com.solarsync.app.data.entity.RawPacketEntity(timestamp = 1, characteristic = "33f2", hex = "A2", decoded = true)))
                assertEquals(1, dao.getRecentSince(0, 10).size)
            }
        } finally {
            db.close()
        }
    }

    /** v3: live_steps (LS05-1 0x09 totals) and sleep_frames (raw, undecoded 0x1D/0x1E). */
    @Test
    fun addsLiveStepsAndSleepFramesTables() = runBlocking {
        val db = open()
        try {
            assertEquals(0, db.count("SELECT COUNT(*) FROM live_steps"))
            assertEquals(0, db.count("SELECT COUNT(*) FROM sleep_frames"))
            db.liveStepsDao().upsert(
                com.solarsync.app.data.entity.LiveStepsEntity("2026-12-09", 40, 0, 40, 1000)
            )
            assertEquals(40, db.count("SELECT totalSteps FROM live_steps WHERE date = '2026-12-09'"))
            db.sleepFrameDao().insert(
                com.solarsync.app.data.entity.SleepFrameEntity(timestamp = 1000, kind = "SLEEP_RECORD", hex = "1E 01 02 03 04 05 06")
            )
            assertEquals(1, db.count("SELECT COUNT(*) FROM sleep_frames"))
        } finally {
            db.close()
        }
    }
}
