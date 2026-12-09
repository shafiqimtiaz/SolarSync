package com.solarsync.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

data class DayDetailUiState(
    val date: LocalDate,
    val summary: DailySummaryEntity?,
    val heartRates: List<HeartRateEntity>,
    val workouts: List<WorkoutSummary>,
    val goal: Int,
    val heightCm: Int,
    val weightKg: Int,
    val metric: Boolean
)

@HiltViewModel
class DayDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val date: LocalDate = LocalDate.parse(checkNotNull(savedState.get<String>("date")))

    private val body = combine(settings.stepGoal, settings.heightCm, settings.weightKg, settings.metric) { g, h, w, m ->
        listOf<Any>(g, h, w, m)
    }

    val state: StateFlow<DayDetailUiState?> = combine(
        repository.getDailySummaries(400),
        repository.getHeartRateRange(date.startMillis(), date.endMillis()),
        repository.observeWorkoutsBetween(date.startMillis(), date.endMillis()).map { list -> list.map { repository.workoutSummary(it) } },
        body
    ) { summaries, hr, workouts, b ->
        DayDetailUiState(
            date = date,
            summary = summaries.firstOrNull { it.date == date.toString() },
            heartRates = hr.sortedBy { it.timestamp },
            workouts = workouts,
            goal = b[0] as Int, heightCm = b[1] as Int, weightKg = b[2] as Int, metric = b[3] as Boolean
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
