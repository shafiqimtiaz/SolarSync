package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.domain.WalkCandidate
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.walkCandidates
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.repository.TrackRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WorkoutsViewModel @Inject constructor(
    private val repository: SensorRepository,
    private val settings: SettingsRepository,
    private val tracks: TrackRepository
) : ViewModel() {

    /** Newest first; null until the first load so the screen doesn't flash the empty state. */
    val workouts: StateFlow<List<WorkoutSummary>?> = repository.observeWorkouts(100)
        .map { list -> list.map { repository.workoutSummary(it) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    /** Step-heavy hours of the last week that could be saved as walks. */
    val walks: StateFlow<List<WalkCandidate>> = combine(
        repository.getStepRange(System.currentTimeMillis() - WALK_LOOKBACK_MS, Long.MAX_VALUE),
        repository.observeWorkouts(100),
        settings.dismissedWalks
    ) { hours, workouts, dismissed -> walkCandidates(hours, workouts, dismissed).take(MAX_WALKS) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    fun saveWalk(startMs: Long) {
        viewModelScope.launch { repository.saveWalk(startMs) }
    }

    fun deleteWorkout(id: Long) {
        viewModelScope.launch {
            tracks.deleteFor(id)
            repository.deleteWorkout(id)
        }
    }

    fun dismissWalk(startMs: Long) = settings.dismissWalk(startMs)

    private companion object {
        const val WALK_LOOKBACK_MS = 7L * 24 * 60 * 60 * 1000
        const val MAX_WALKS = 3
    }
}
