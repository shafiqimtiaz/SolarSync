package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.WALK_SPORT_KIND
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
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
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

    /** The GPS points of a workout; empty for one the watch recorded. */
    suspend fun trackFor(workoutId: Long): List<TrackPoint> = tracks.pointsFor(workoutId)

    fun saveWalk(startMs: Long) {
        viewModelScope.launch { repository.saveWalk(startMs) }
    }

    /**
     * Deletes the workout and its track, and returns an undo that puts both back. A deleted walk's hour is
     * also dismissed, so it is not offered as a walk again (until undone).
     */
    suspend fun deleteWorkout(workout: WorkoutEntity): () -> Unit {
        val hour = Instant.ofEpochMilli(workout.startTime).atZone(ZoneId.systemDefault()).truncatedTo(ChronoUnit.HOURS).toInstant().toEpochMilli()
        val isWalk = workout.sportKind == WALK_SPORT_KIND
        if (isWalk) settings.dismissWalk(hour)
        val points = tracks.entitiesFor(workout.id)
        tracks.deleteFor(workout.id)
        repository.deleteWorkout(workout.id)
        return {
            viewModelScope.launch {
                repository.restoreWorkout(workout)
                tracks.restore(points)
                if (isWalk) settings.undismissWalk(hour)
            }
        }
    }

    fun renameWorkout(id: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.renameWorkout(id, trimmed) }
    }

    fun dismissWalk(startMs: Long) = settings.dismissWalk(startMs)

    private companion object {
        const val WALK_LOOKBACK_MS = 7 * DAY_MS
        const val MAX_WALKS = 3
    }
}
