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
        combine(range, today, ::Pair), hourly, repository.todaySteps, repository.getDailySummaries(SUMMARY_DAYS), body
    ) { (r, t), rows, live, summaries, b ->
        StepsUiState(
            range = r, today = t, hourly = rows,
            todayTotal = maxOf(live, rows.sumOf { it.steps }),
            summaries = summaries,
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
    val canSync: StateFlow<Boolean> = repository.isConnected.stateIn(viewModelScope, WhileUiSubscribed, false)

    private companion object {
        const val SUMMARY_DAYS = 400
        const val KEY_RANGE = "range"
    }
}
