package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class StepsViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    private val _steps = MutableStateFlow<List<StepEntity>>(emptyList())
    val steps: StateFlow<List<StepEntity>> = _steps.asStateFlow()

    private val _stats = MutableStateFlow(StepStats(0, 0, 0, 0f))
    val stats: StateFlow<StepStats> = _stats.asStateFlow()

    init {
        viewModelScope.launch {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val now = System.currentTimeMillis()

            repository.getStepRange(startOfDay, now).collect { stepList ->
                _steps.value = stepList
                if (stepList.isNotEmpty()) {
                    val total = stepList.sumOf { it.steps }
                    val run = stepList.sumOf { it.runSteps }
                    val walk = stepList.sumOf { it.walkSteps }
                    val avg = if (stepList.isNotEmpty()) total.toFloat() / stepList.size else 0f
                    _stats.value = StepStats(total, run, walk, avg)
                }
            }
        }
    }

    fun syncSteps() = repository.syncSteps()

    data class StepStats(val total: Int, val runSteps: Int, val walkSteps: Int, val avgPerHour: Float)
}
