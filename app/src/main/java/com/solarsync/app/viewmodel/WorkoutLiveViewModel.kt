package com.solarsync.app.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.trackDistanceMeters
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.repository.TrackRepository
import com.solarsync.app.service.GpsWorkoutService
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The outdoor workout that is running now: its track, distance and the watch heart rate. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutLiveViewModel @Inject constructor(
    repository: SensorRepository,
    private val tracks: TrackRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    val workout: StateFlow<WorkoutEntity?> = repository.observeOpenOutdoorWorkout()
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    val points: StateFlow<List<TrackPoint>> = workout
        .flatMapLatest { active -> if (active == null) flowOf(emptyList()) else tracks.observePointsFor(active.id) }
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val distanceMeters: StateFlow<Double> = points
        .map { trackDistanceMeters(it) }
        .stateIn(viewModelScope, WhileUiSubscribed, 0.0)

    val heartRate: StateFlow<Int?> = repository.liveHeartRate

    val kmAlert: StateFlow<Boolean> = settings.kmAlert

    fun setKmAlert(on: Boolean) = settings.setKmAlert(on)

    fun start(context: Context) = GpsWorkoutService.start(context)

    fun stop(context: Context) = GpsWorkoutService.stop(context)

    suspend fun gpxFor(workout: WorkoutEntity): String? = tracks.gpxFor(workout)
}
