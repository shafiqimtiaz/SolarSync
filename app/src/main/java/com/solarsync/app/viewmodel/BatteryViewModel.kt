package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class BatteryViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    private val _batteryHistory = MutableStateFlow<List<BatteryEntity>>(emptyList())
    val batteryHistory: StateFlow<List<BatteryEntity>> = _batteryHistory.asStateFlow()

    val currentBattery = repository.batteryLevel

    private val _drainRate = MutableStateFlow<Float?>(null) // % per hour
    val drainRate: StateFlow<Float?> = _drainRate.asStateFlow()

    init {
        viewModelScope.launch {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val now = System.currentTimeMillis()

            repository.getBatteryHistory(startOfDay, now).collect { history ->
                _batteryHistory.value = history
                if (history.size >= 2) {
                    val oldest = history.first()
                    val newest = history.last()
                    val hoursDiff = (newest.timestamp - oldest.timestamp) / (1000f * 60 * 60)
                    if (hoursDiff > 0) {
                        val percentDrop = oldest.percent - newest.percent
                        if (percentDrop > 0) {
                            _drainRate.value = percentDrop / hoursDiff
                        }
                    }
                }
            }
        }
    }

    fun syncBattery() = repository.syncAllData()
}
