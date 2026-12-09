package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class WorkoutsViewModel @Inject constructor(repository: SensorRepository) : ViewModel() {

    /** Newest first; null until the first load so the screen doesn't flash the empty state. */
    val workouts: StateFlow<List<WorkoutSummary>?> = repository.observeWorkouts(100)
        .map { list -> list.map { repository.workoutSummary(it) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, null)
}
