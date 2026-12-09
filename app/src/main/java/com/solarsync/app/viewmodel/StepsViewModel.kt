package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.domain.StatsRange
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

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

@HiltViewModel
class StepsViewModel @Inject constructor(
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val today = LocalDate.now()
    private val range = MutableStateFlow(StatsRange.DAY)

    private val body = combine(settings.stepGoal, settings.heightCm, settings.weightKg, settings.metric) { g, h, w, m ->
        listOf<Any>(g, h, w, m)
    }

    val state: StateFlow<StepsUiState> = combine(
        range,
        repository.getStepRange(today.startMillis(), today.endMillis()),
        repository.todaySteps,
        repository.getDailySummaries(SUMMARY_DAYS),
        body
    ) { r, hourly, todaySteps, summaries, b ->
        val rows = hourly.sortedBy { it.timestamp }
        StepsUiState(
            range = r, today = today, hourly = rows,
            todayTotal = maxOf(todaySteps, rows.sumOf { it.steps }),
            summaries = summaries,
            goal = b[0] as Int, heightCm = b[1] as Int, weightKg = b[2] as Int, metric = b[3] as Boolean
        )
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000),
        StepsUiState(StatsRange.DAY, today, emptyList(), 0, emptyList(), settings.stepGoal.value, settings.heightCm.value, settings.weightKg.value, settings.metric.value)
    )

    fun setRange(value: StatsRange) { range.value = value }
    fun syncSteps() = repository.syncSteps()

    private companion object {
        const val SUMMARY_DAYS = 400
    }
}
