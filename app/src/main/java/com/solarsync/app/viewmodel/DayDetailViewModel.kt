package com.solarsync.app.viewmodel

import androidx.compose.runtime.Immutable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

@Immutable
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

    // A malformed argument (it can only come from a hand-made deep link) falls back to today instead of crashing.
    private val date: LocalDate = savedState.get<String>("date")
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()

    private val body = combine(settings.stepGoal, settings.heightCm, settings.weightKg, settings.metric) { g, h, w, m ->
        listOf<Any>(g, h, w, m)
    }

    val state: StateFlow<DayDetailUiState?> = combine(
        repository.observeDailySummary(date),
        repository.getHeartRateRange(date.startMillis(), date.endMillis()),
        repository.observeWorkoutsBetween(date.startMillis(), date.endMillis()).map { list -> list.map { repository.workoutSummary(it) } },
        body
    ) { summary, hr, workouts, b ->
        DayDetailUiState(
            date = date,
            summary = summary,
            heartRates = hr,
            workouts = workouts,
            goal = b[0] as Int, heightCm = b[1] as Int, weightKg = b[2] as Int, metric = b[3] as Boolean
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, null)
}
