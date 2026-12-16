package com.solarsync.app.repository

import android.content.Context
import androidx.room.Room
import com.solarsync.app.data.SolarSyncDatabase
import com.solarsync.app.data.entity.TrackPointEntity
import com.solarsync.app.data.entity.WorkoutEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The delete-then-undo steps WorkoutsViewModel.deleteWorkout runs, on a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutUndoTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, SolarSyncDatabase::class.java).allowMainThreadQueries().build()
    private val tracks = TrackRepository(db.trackDao())

    @After fun close() = db.close()

    @Test fun undoBringsBackTheWorkoutUnderItsIdWithItsTrack() = runBlocking {
        val workouts = db.workoutDao()
        val id = workouts.insert(WorkoutEntity(startTime = 6_000, endTime = 9_000, sportKind = 0x81, sportName = "Walk"))
        val workout = workouts.findByStart(6_000, 0x81)!!
        tracks.restore(listOf(6_500L, 7_500L).map { TrackPointEntity(workoutId = id, timestamp = it, lat = 38.7, lon = -9.1) })

        // delete
        val points = tracks.entitiesFor(id)
        tracks.deleteFor(id)
        workouts.delete(id)
        assertNull(workouts.findByStart(6_000, 0x81))
        assertTrue(tracks.entitiesFor(id).isEmpty())

        // undo
        workouts.insert(workout)
        tracks.restore(points)
        assertEquals(workout, workouts.findByStart(6_000, 0x81))
        assertEquals(points, tracks.entitiesFor(id))
    }
}
