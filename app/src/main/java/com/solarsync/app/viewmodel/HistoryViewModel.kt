package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    private val _dailySummaries = MutableStateFlow<List<DailySummaryEntity>>(emptyList())
    val dailySummaries: StateFlow<List<DailySummaryEntity>> = _dailySummaries.asStateFlow()

    private val _allTimeStats = MutableStateFlow(SensorRepository.AllTimeStats(0, 0))
    val allTimeStats: StateFlow<SensorRepository.AllTimeStats> = _allTimeStats.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getDailySummaries(30).collect {
                _dailySummaries.value = it
            }
        }

        viewModelScope.launch {
            _allTimeStats.value = repository.getAllTimeStats()
        }
    }
}
