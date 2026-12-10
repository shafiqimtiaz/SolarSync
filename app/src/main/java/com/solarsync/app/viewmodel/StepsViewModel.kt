package com.solarsync.app.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.domain.StatsRange
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class StepsUiState(
    val range: StatsRange,
    val today: LocalDate,
    /** Today's hourly rows, oldest first. */
    val hourly: List<StepEntity>,
    val todayTotal: Int,
    val summaries: List<DailySummaryEntity>,
    val goal: Int,
    val heightCm: Int,
    val weightKg: Int,
    val metric: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StepsViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val today = todayFlow().stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())
    private val range = savedState.getStateFlow(KEY_RANGE, StatsRange.DAY.name).map { StatsRange.fromName(it) }

    private val body = combine(settings.stepGoal, settings.heightCm, settings.weightKg, settings.metric) { g, h, w, m ->
        Body(g, h, w, m)
    }

    private data class Body(val goal: Int, val heightCm: Int, val weightKg: Int, val metric: Boolean)

    private val hourly = today.flatMapLatest { repository.getStepRange(it.startMillis(), it.endMillis()) }

    val state: StateFlow<StepsUiState> = combine(
        range, today, hourly, repository.todaySteps, repository.getDailySummaries(SUMMARY_DAYS), body
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val rows = values[2] as List<StepEntity>
        val b = values[5] as Body
        StepsUiState(
            range = values[0] as StatsRange, today = values[1] as LocalDate, hourly = rows,
            todayTotal = maxOf(values[3] as Int, rows.sumOf { it.steps }),
            summaries = values[4] as List<DailySummaryEntity>,
            goal = b.goal, heightCm = b.heightCm, weightKg = b.weightKg, metric = b.metric
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope, WhileUiSubscribed,
            StepsUiState(
                StatsRange.DAY, LocalDate.now(), emptyList(), 0, emptyList(),
                settings.stepGoal.value, settings.heightCm.value, settings.weightKg.value, settings.metric.value
            )
        )

    fun setRange(value: StatsRange) { savedState[KEY_RANGE] = value.name }
    fun syncSteps() = repository.syncAllData()
    val isSyncing: StateFlow<Boolean> = repository.isSyncing
    val canSync: StateFlow<Boolean> = repository.connectionState
        .map { it is com.solarsync.app.ble.HaylouConnectionManager.ConnectionState.Connected }
        .stateIn(viewModelScope, WhileUiSubscribed, false)

    private companion object {
        const val SUMMARY_DAYS = 400
        const val KEY_RANGE = "range"
    }
}
