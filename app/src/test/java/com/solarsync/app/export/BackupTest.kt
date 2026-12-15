package com.solarsync.app.export

import android.content.Context
import androidx.room.Room
import com.solarsync.app.data.SolarSyncDatabase
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.MinuteStepEntity
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.data.entity.TrackPointEntity
import com.solarsync.app.data.entity.WorkoutEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private fun newDb() = Room.inMemoryDatabaseBuilder(context, SolarSyncDatabase::class.java).allowMainThreadQueries().build()
    private val source = newDb()
    private val target = newDb()

    @After fun close() {
        source.close()
        target.close()
    }

    private suspend fun fill(db: SolarSyncDatabase) {
        db.stepDao().insert(StepEntity(1_000, 500, 100, 400, 2026, 12, 15, 9, 0))
        db.minuteStepDao().insert(MinuteStepEntity(60_000, 42))
        db.heartRateDao().insert(HeartRateEntity(2_000, 61, 1))
        db.batteryDao().insert(BatteryEntity(3_000, 77))
        db.dailySummaryDao().upsert(DailySummaryEntity("2026-12-15", 9000, 64.5f, 120, 50, 33, 4_000, 55))
        db.sleepFrameDao().insert(SleepFrameEntity(timestamp = 5_000, kind = "SLEEP_RECORD", hex = "1e01"))
        val id = db.workoutDao().insert(WorkoutEntity(startTime = 6_000, endTime = 7_000, sportKind = 0x80, sportName = "Outdoor\tworkout"))
        db.trackDao().insert(TrackPointEntity(workoutId = id, timestamp = 6_500, lat = 38.7, lon = -9.1, altitude = null, accuracy = 4f))
    }

    @Test fun restoreCopiesEverythingAndTwiceAddsNothing() = runBlocking {
        fill(source)
        val zip = Backup(source).write(context.cacheDir).readBytes()
        val restore = Backup(target)
        restore.restore(ByteArrayInputStream(zip))
        restore.restore(ByteArrayInputStream(zip))

        assertEquals(500, target.stepDao().getPage(Long.MIN_VALUE, 10).single().steps)
        assertEquals(42, target.minuteStepDao().getPage(Long.MIN_VALUE, 10).single().steps)
        assertEquals(61, target.heartRateDao().getPage(Long.MIN_VALUE, 10).single().bpm)
        assertEquals(77, target.batteryDao().getPage(Long.MIN_VALUE, 10).single().percent)
        assertEquals(55, target.dailySummaryDao().getAll().single().restingHeartRate)
        assertEquals("1e01", target.sleepFrameDao().getSinceOnce(0).single().hex)
        val workout = target.workoutDao().getAll().single()
        assertEquals("Outdoor workout", workout.sportName)
        assertEquals(7_000L, workout.endTime)
        assertEquals(4f, target.trackDao().getFor(workout.id).single().accuracy)
        assertEquals(1, target.sleepFrameDao().getCount().first())
    }

    @Test fun otherZipsAreRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { Backup(target).restore(ByteArrayInputStream(ByteArray(0))) }
        }
    }
}
