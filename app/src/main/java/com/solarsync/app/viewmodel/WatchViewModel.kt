package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.SavedDevice
import com.solarsync.app.ble.SensorData
import com.solarsync.app.ble.WatchFaceUploadState
import com.solarsync.app.domain.batteryDrainPerHour
import com.solarsync.app.domain.batteryTimeLeftText
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Everything the Watch screen and the More tab show about the saved watch. */
data class WatchUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val device: SavedDevice? = null,
    val battery: Int? = null,
    /** When the latest battery level arrived. */
    val batteryAt: Long? = null,
    val drainPerHour: Float? = null,
    /** \"About 9 days left\" from the 14-day battery history; null until there is a drain. */
    val timeLeft: String? = null,
    val firmware: String? = null,
    val lastSyncMs: Long = 0L,
    val isSyncing: Boolean = false,
    val watchFace: SensorData.WatchFaceInfo? = null,
    val upload: WatchFaceUploadState = WatchFaceUploadState.Idle,
    /** The last few frames the watch sent while an upload ran. */
    val uploadFrames: List<String> = emptyList()
)

@HiltViewModel
class WatchViewModel @Inject constructor(
    private val repository: SensorRepository
) : ViewModel() {

    private val batteryHistory = repository.getBatteryHistory(
        System.currentTimeMillis() - HISTORY_MS,
        Long.MAX_VALUE
    )

    private val battery = combine(
        repository.batteryLevel,
        repository.getLatestBattery(),
        batteryHistory
    ) { level, latest, history ->
        // After a restart the live level is null until the watch answers; the stored reading fills the gap.
        val percent = level ?: latest?.percent
        val drain = batteryDrainPerHour(history)
        BatteryInfo(percent, latest?.timestamp, drain, batteryTimeLeftText(percent, drain))
    }.flowOn(Dispatchers.Default)

    private val details = combine(
        repository.firmwareVersion,
        repository.lastSyncMs,
        repository.isSyncing
    ) { firmware, lastSync, syncing -> Triple(firmware, lastSync, syncing) }

    private val face = combine(
        repository.watchFaceInfo,
        repository.watchFaceUploadState,
        repository.watchFaceUploadFrames
    ) { info, upload, frames -> Triple(info, upload, frames) }

    val state: StateFlow<WatchUiState> = combine(
        repository.connectionState,
        repository.savedDevice,
        battery,
        details,
        face
    ) { connection, device, b, d, f ->
        WatchUiState(
            connection = connection,
            device = device,
            battery = b.percent,
            batteryAt = b.at,
            drainPerHour = b.drain,
            timeLeft = b.timeLeft,
            firmware = d.first,
            lastSyncMs = d.second,
            isSyncing = d.third,
            watchFace = f.first,
            upload = f.second,
            uploadFrames = f.third
        )
    }.stateIn(viewModelScope, WhileUiSubscribed, WatchUiState())

    init {
        // The watch only answers the face query while connected; ask once per connection.
        viewModelScope.launch {
            repository.connectionState
                .map { it is ConnectionState.Connected }
                .distinctUntilChanged()
                .filter { it }
                .collect { repository.queryWatchFace() }
        }
    }

    fun syncNow() = repository.syncAllData()
    fun readWatchFace() = repository.queryWatchFace()
    fun chooseWatchFaceFile(name: String, bytes: ByteArray) = repository.chooseWatchFaceFile(name, bytes)
    fun clearWatchFaceUpload() = repository.clearWatchFaceUpload()
    fun startWatchFaceUpload() = repository.startWatchFaceUpload()
    fun cancelWatchFaceUpload() = repository.cancelWatchFaceUpload()
    fun connect() = repository.connectSaved()
    fun disconnect() = repository.disconnect()
    fun forget() = repository.forgetDevice()

    private data class BatteryInfo(val percent: Int?, val at: Long?, val drain: Float?, val timeLeft: String?)

    private companion object {
        /** Two weeks of readings is enough to average the drain without the first days dominating. */
        const val HISTORY_MS = 14L * 24 * 60 * 60 * 1000
    }
}
