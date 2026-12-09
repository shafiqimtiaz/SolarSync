package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.goalStreak
import com.solarsync.app.domain.startMillis
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    val connectionState = repository.connectionState
    val batteryLevel = repository.batteryLevel
    val isSyncing = repository.isSyncing
    val discoveredDevices = repository.discoveredDevices
    val savedDevice = repository.savedDevice
    val lastSyncMs = repository.lastSyncMs

    val stepGoal = settings.stepGoal
    val heightCm = settings.heightCm
    val weightKg = settings.weightKg
    val metric = settings.metric

    private val _todayStats = MutableStateFlow(SensorRepository.TodayStats(0, 0f, 0, 0, 0, 0))
    val todayStats: StateFlow<SensorRepository.TodayStats> = _todayStats.asStateFlow()

    private val today = LocalDate.now()

    private val summaries = repository.getDailySummaries(SUMMARY_DAYS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<DailySummaryEntity>())

    /** Today's row from daily_summary: active minutes and resting heart rate. */
    val todaySummary: StateFlow<DailySummaryEntity?> = summaries
        .map { list -> list.firstOrNull { it.date == today.toString() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val streak: StateFlow<Int> = combine(summaries, todayStats, settings.stepGoal) { list, stats, goal ->
        val byDate = list.associate { LocalDate.parse(it.date) to it.totalSteps }.toMutableMap()
        byDate[today] = maxOf(byDate[today] ?: 0, stats.totalSteps)
        goalStreak(byDate, goal, today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val todayWorkouts: StateFlow<List<WorkoutEntity>> = repository
        .observeWorkoutsBetween(today.startMillis(), today.endMillis())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _recentHeartRates = MutableStateFlow<List<HeartRateEntity>>(emptyList())
    val recentHeartRates: StateFlow<List<HeartRateEntity>> = _recentHeartRates.asStateFlow()

    private val _recentSteps = MutableStateFlow<List<StepEntity>>(emptyList())
    val recentSteps: StateFlow<List<StepEntity>> = _recentSteps.asStateFlow()

    init {
        viewModelScope.launch {
            _todayStats.value = repository.getTodayStats()
        }

        viewModelScope.launch {
            repository.getHeartRateRange(today.startMillis(), System.currentTimeMillis()).collect {
                _recentHeartRates.value = it
            }
        }

        viewModelScope.launch {
            repository.getStepRange(today.startMillis(), System.currentTimeMillis()).collect {
                _recentSteps.value = it
            }
        }

        // Refresh stats periodically
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                _todayStats.value = repository.getTodayStats()
            }
        }
    }

    fun startScan() = repository.startScan()
    fun stopScan() = repository.stopScan()
    fun connectSaved() = repository.connectSaved()
    fun connectToDevice(address: String, name: String?) = repository.connectToDevice(address, name)
    fun forgetDevice() = repository.forgetDevice()
    fun disconnect() = repository.disconnect()
    fun syncAllData() = repository.syncAllData()
    fun syncTime() = repository.syncTime()

    private companion object {
        const val SUMMARY_DAYS = 400
    }
}
