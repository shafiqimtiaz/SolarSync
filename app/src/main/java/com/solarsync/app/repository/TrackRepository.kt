package com.solarsync.app.repository

import com.solarsync.app.data.dao.TrackDao
import com.solarsync.app.data.entity.TrackPointEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.gpxFor
import com.solarsync.app.domain.trackDistanceMeters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores the GPS points of phone-recorded workouts and turns them into a GPX file. */
@Singleton
class TrackRepository @Inject constructor(private val dao: TrackDao) {

    suspend fun add(point: TrackPointEntity) = dao.insert(point)

    suspend fun entitiesFor(workoutId: Long): List<TrackPointEntity> = dao.getFor(workoutId)

    suspend fun restore(points: List<TrackPointEntity>) = dao.insertAll(points)

    suspend fun pointsFor(workoutId: Long): List<TrackPoint> = dao.getFor(workoutId).map { it.toDomain() }

    fun observePointsFor(workoutId: Long): Flow<List<TrackPoint>> = dao.observeFor(workoutId).map { list -> list.map { it.toDomain() } }

    /** Every recorded track, by workout. */
    suspend fun allTracks(): List<List<TrackPoint>> =
        dao.getAll().groupBy { it.workoutId }.values.map { track -> track.map { it.toDomain() } }

    suspend fun countFor(workoutId: Long): Int = dao.countFor(workoutId)

    suspend fun deleteFor(workoutId: Long) = dao.deleteFor(workoutId)

    suspend fun deleteAll() = dao.deleteAll()

    suspend fun distanceMeters(workoutId: Long): Double = trackDistanceMeters(pointsFor(workoutId))

    /** GPX text for [workout], or null when the workout has no points. */
    suspend fun gpxFor(workout: WorkoutEntity): String? {
        val points = pointsFor(workout.id)
        if (points.isEmpty()) return null
        return gpxFor(workout.sportName, points)
    }

    private fun TrackPointEntity.toDomain() = TrackPoint(timestamp, lat, lon, altitude, accuracy)
}
