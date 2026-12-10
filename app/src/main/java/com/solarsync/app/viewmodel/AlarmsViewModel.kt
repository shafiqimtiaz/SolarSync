package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AlarmsUiState(
    val alarms: List<AlarmSlot> = emptyList(),
    /** True while an LS05 is connected, so a change goes to the watch straight away. */
    val watchReady: Boolean = false
)

@HiltViewModel
class AlarmsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    repository: SensorRepository
) : ViewModel() {

    val state: StateFlow<AlarmsUiState> = combine(
        settings.alarms, repository.connectionState, repository.watchModel
    ) { alarms, connection, model ->
        AlarmsUiState(alarms, watchReady = connection is ConnectionState.Connected && model == WatchModel.LS05_1)
    }.stateIn(viewModelScope, WhileUiSubscribed, AlarmsUiState(settings.alarms.value))

    fun setAlarm(alarm: AlarmSlot) = settings.setAlarm(alarm)
}
