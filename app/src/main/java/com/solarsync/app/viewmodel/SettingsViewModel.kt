package com.solarsync.app.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.ble.identifyWatchModel
import com.solarsync.app.export.CsvExporter
import com.solarsync.app.health.ConnectionHealthMonitor
import com.solarsync.app.health.HealthConnectUi
import com.solarsync.app.health.HealthSyncManager
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.AppEntry
import com.solarsync.app.settings.SettingsRepository
import com.solarsync.app.settings.loadLaunchableApps
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import com.solarsync.app.export.Backup
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val settings: SettingsRepository,
    private val repository: SensorRepository,
    private val exporter: CsvExporter,
    private val backup: Backup,
    private val health: ConnectionHealthMonitor,
    private val healthSync: HealthSyncManager
) : ViewModel() {

    val savedDevice = repository.savedDevice
    val firmwareVersion = repository.firmwareVersion
    val weatherStatus = repository.weatherStatus
    val healthItems = health.items
    val settingAcks = repository.settingAcks
    val watchConnected: StateFlow<Boolean> = repository.connectionState
        .map { it is HaylouConnectionManager.ConnectionState.Connected }
        .stateIn(viewModelScope, WhileUiSubscribed, false)

    /** The connected watch is an LS05-1, or, while the model is not known yet, the saved watch is named like one. */
    val watchIsLs05: StateFlow<Boolean> = combine(repository.watchModel, repository.savedDevice) { model, device ->
        val known = if (model == WatchModel.UNKNOWN) identifyWatchModel(device?.name, null) else model
        known == WatchModel.LS05_1
    }.stateIn(viewModelScope, WhileUiSubscribed, false)

    fun refreshHealth() = health.refresh()

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)
    /** Null while the list is loading. */
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    private val _sendingWeather = MutableStateFlow(false)
    val sendingWeather: StateFlow<Boolean> = _sendingWeather.asStateFlow()

    private val _healthConnect = MutableStateFlow(HealthConnectUi())
    val healthConnect: StateFlow<HealthConnectUi> = _healthConnect.asStateFlow()

    init {
        viewModelScope.launch { _apps.value = withContext(Dispatchers.IO) { loadLaunchableApps(context) } }
        refreshHealthConnect()
    }

    fun refreshHealthConnect() {
        viewModelScope.launch {
            val status = healthSync.status()
            _healthConnect.value = _healthConnect.value.copy(
                enabled = status.enabled,
                available = status.available,
                granted = status.granted,
                lastSyncAt = status.lastSyncAt
            )
        }
    }

    /** Permission strings for the Health Connect request screen. */
    fun healthPermissions(): Set<String> = healthSync.permissions

    fun setHealthConnectEnabled(v: Boolean) {
        settings.setHealthConnectEnabled(v)
        _healthConnect.value = _healthConnect.value.copy(enabled = v, message = null)
        if (v) {
            refreshHealthConnect()
            if (_healthConnect.value.granted) syncHealthConnect()
        }
    }

    fun healthAccessDenied() {
        _healthConnect.value = _healthConnect.value.copy(message = "Access was not allowed.")
    }

    fun syncHealthConnect() {
        if (_healthConnect.value.busy) return
        viewModelScope.launch {
            _healthConnect.value = _healthConnect.value.copy(busy = true, message = null)
            val result = healthSync.sync()
            val status = healthSync.status()
            _healthConnect.value = _healthConnect.value.copy(
                busy = false,
                available = status.available,
                granted = status.granted,
                lastSyncAt = status.lastSyncAt,
                message = result.message
            )
        }
    }

    fun sendWeatherNow() {
        val city = settings.weatherCity.value
        if (_sendingWeather.value) return
        viewModelScope.launch {
            _sendingWeather.value = true
            repository.updateWeather(city)
            _sendingWeather.value = false
        }
    }

    fun forgetWatch() = repository.forgetDevice()

    fun deleteAllData() {
        viewModelScope.launch { repository.deleteAllData() }
    }

    suspend fun exportCsv(): File = exporter.export(context.cacheDir)

    suspend fun backup(): File = backup.write(context.cacheDir)

    /** Merges a backup into this phone's data; returns the rows read. */
    suspend fun restore(uri: Uri): Int {
        val rows = context.contentResolver.openInputStream(uri)?.use { backup.restore(it) } ?: error("Cannot open the file")
        com.solarsync.app.widget.SolarWidget.refresh(context)
        return rows
    }
}
