package com.solarsync.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.domain.trackBpm
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.repository.TrackRepository
import com.solarsync.app.ui.WORKOUT_ARG
import com.solarsync.app.ui.components.MapRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The routes on the map screen: one workout's in its heart rate colours, live if it still records, or all of them. */
@HiltViewModel
class MapViewModel @Inject constructor(
    savedState: SavedStateHandle,
    repository: SensorRepository,
    tracks: TrackRepository
) : ViewModel() {

    private val workoutId = savedState.get<Long>(WORKOUT_ARG) ?: 0L

    private val source: Flow<List<MapRoute>> =
        if (workoutId == 0L) flow { emit(tracks.allTracks().map { MapRoute(it) }) }
        else tracks.observePointsFor(workoutId).map { points ->
            if (points.isEmpty()) emptyList()
            else listOf(MapRoute(points, trackBpm(points, repository.heartRatesBetween(points.first().timestamp, points.last().timestamp))))
        }

    /** Null until the first load. */
    val routes: StateFlow<List<MapRoute>?> = source
        .map { list -> list.filter { it.points.size > 1 } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, null)
}
