package com.solarsync.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrendsViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    /** Newest first, at most 400 days. */
    val dailySummaries: StateFlow<List<DailySummaryEntity>> = repository.getDailySummaries(SUMMARY_DAYS)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val allTimeStats: StateFlow<SensorRepository.AllTimeStats> = dailySummaries
        .mapLatest { repository.getAllTimeStats() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, SensorRepository.AllTimeStats(0, 0))

    val today: StateFlow<LocalDate> = todayFlow().stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    /** The month shown in the calendar; saved so rotation and process death keep it. */
    val month: StateFlow<YearMonth> = savedState.getStateFlow<String?>(KEY_MONTH, null)
        .combine(today) { saved, now ->
            saved?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: YearMonth.from(now)
        }
        .stateIn(viewModelScope, WhileUiSubscribed, YearMonth.now())

    val stepGoal = settings.stepGoal

    fun setMonth(value: YearMonth) { savedState[KEY_MONTH] = value.toString() }

    private companion object {
        const val SUMMARY_DAYS = 400
        const val KEY_MONTH = "month"
    }
}
