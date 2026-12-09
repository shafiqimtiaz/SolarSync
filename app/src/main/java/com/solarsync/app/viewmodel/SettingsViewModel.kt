package com.solarsync.app.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.export.CsvExporter
import com.solarsync.app.health.ConnectionHealthMonitor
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val settings: SettingsRepository,
    private val repository: SensorRepository,
    private val exporter: CsvExporter,
    private val health: ConnectionHealthMonitor
) : ViewModel() {

    val savedDevice = repository.savedDevice
    val firmwareVersion = repository.firmwareVersion
    val weatherStatus = repository.weatherStatus
    val healthItems = health.items

    fun refreshHealth() = health.refresh()

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)
    /** Null while the list is loading. */
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    private val _sendingWeather = MutableStateFlow(false)
    val sendingWeather: StateFlow<Boolean> = _sendingWeather.asStateFlow()

    init {
        viewModelScope.launch { _apps.value = withContext(Dispatchers.IO) { loadLaunchableApps(context) } }
    }

    fun sendWeatherNow() {
        val city = settings.weatherCity.value
        if (city.isBlank() || _sendingWeather.value) return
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
}
