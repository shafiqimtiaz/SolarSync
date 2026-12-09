package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

@HiltViewModel
class TrendsViewModel @Inject constructor(
    repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    val dailySummaries: StateFlow<List<DailySummaryEntity>> = repository.getDailySummaries(SUMMARY_DAYS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _allTimeStats = MutableStateFlow(SensorRepository.AllTimeStats(0, 0))
    val allTimeStats: StateFlow<SensorRepository.AllTimeStats> = _allTimeStats.asStateFlow()

    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    val stepGoal = settings.stepGoal

    init {
        viewModelScope.launch {
            _allTimeStats.value = repository.getAllTimeStats()
        }
    }

    fun setMonth(value: YearMonth) { _month.value = value }

    private companion object {
        const val SUMMARY_DAYS = 400
    }
}
