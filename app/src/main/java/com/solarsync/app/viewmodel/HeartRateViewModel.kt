package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class HeartRateViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    private val _heartRates = MutableStateFlow<List<HeartRateEntity>>(emptyList())
    val heartRates: StateFlow<List<HeartRateEntity>> = _heartRates.asStateFlow()

    private val _stats = MutableStateFlow(HrStats(0f, 0, 0))
    val stats: StateFlow<HrStats> = _stats.asStateFlow()

    init {
        viewModelScope.launch {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val now = System.currentTimeMillis()

            repository.getHeartRateRange(startOfDay, now).collect { rates ->
                _heartRates.value = rates
                if (rates.isNotEmpty()) {
                    val avg = rates.map { it.bpm }.average().toFloat()
                    val max = rates.maxOf { it.bpm }
                    val min = rates.minOf { it.bpm }
                    _stats.value = HrStats(avg, max, min)
                }
            }
        }
    }

    fun syncHeartRate() = repository.syncHeartRate()

    data class HrStats(val avg: Float, val max: Int, val min: Int)
}
