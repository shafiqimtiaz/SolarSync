package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.domain.BatteryDay
import com.solarsync.app.domain.batteryDays
import com.solarsync.app.domain.batteryDrainPerHour
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BatteryViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    /** Today's readings, oldest first; follows the date when midnight passes. */
    val batteryHistory: StateFlow<List<BatteryEntity>> = todayFlow()
        .flatMapLatest { date: LocalDate -> repository.getBatteryHistory(date.startMillis(), date.endMillis()) }
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val currentBattery = repository.batteryLevel

    /** Points gained and used per day over the last 14 days. */
    val days: StateFlow<List<BatteryDay>> = todayFlow()
        .flatMapLatest { date: LocalDate ->
            repository.getBatteryHistory(date.minusDays(DAYS - 1L).startMillis(), date.endMillis()).map { batteryDays(it, date, DAYS) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** Percent per hour, or null when there is no downward trend yet. */
    val drainRate: StateFlow<Float?> = batteryHistory
        .map { batteryDrainPerHour(it) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    val isSyncing: StateFlow<Boolean> = repository.isSyncing
    val canSync: StateFlow<Boolean> = repository.connectionState
        .map { it is com.solarsync.app.ble.HaylouConnectionManager.ConnectionState.Connected }
        .stateIn(viewModelScope, WhileUiSubscribed, false)

    fun syncBattery() = repository.syncAllData()

    private companion object {
        const val DAYS = 14
    }
}
