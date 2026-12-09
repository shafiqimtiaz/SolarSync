package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    val connectionState = repository.connectionState
    val batteryLevel = repository.batteryLevel
    val isSyncing = repository.isSyncing
    val discoveredDevices = repository.discoveredDevices
    val savedDevice = repository.savedDevice

    private val _todayStats = MutableStateFlow(SensorRepository.TodayStats(0, 0f, 0, 0, 0, 0))
    val todayStats: StateFlow<SensorRepository.TodayStats> = _todayStats.asStateFlow()

    private val _recentHeartRates = MutableStateFlow<List<HeartRateEntity>>(emptyList())
    val recentHeartRates: StateFlow<List<HeartRateEntity>> = _recentHeartRates.asStateFlow()

    private val _recentSteps = MutableStateFlow<List<StepEntity>>(emptyList())
    val recentSteps: StateFlow<List<StepEntity>> = _recentSteps.asStateFlow()

    init {
        viewModelScope.launch {
            _todayStats.value = repository.getTodayStats()
        }

        viewModelScope.launch {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val now = System.currentTimeMillis()

            repository.getHeartRateRange(startOfDay, now).collect {
                _recentHeartRates.value = it
            }
        }

        viewModelScope.launch {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val now = System.currentTimeMillis()

            repository.getStepRange(startOfDay, now).collect {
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
}
