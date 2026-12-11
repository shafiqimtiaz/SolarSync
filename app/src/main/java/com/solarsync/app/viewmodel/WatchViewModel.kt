package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.FaceFile
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.SavedDevice
import com.solarsync.app.ble.SensorData
import com.solarsync.app.ble.WatchFaceUploadState
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.domain.batteryDrainPerHour
import com.solarsync.app.domain.batteryGainedSince
import com.solarsync.app.domain.startMillis
import com.solarsync.app.domain.batteryTimeLeftText
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Everything the Watch tab shows about the saved watch. */
data class WatchUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val device: SavedDevice? = null,
    val battery: Int? = null,
    /** When the latest battery level arrived. */
    val batteryAt: Long? = null,
    val drainPerHour: Float? = null,
    /** Percentage points the battery rose today, from solar or the cable. */
    val gainedToday: Int = 0,
    /** \"About 9 days left\" from the 14-day battery history; null until there is a drain. */
    val timeLeft: String? = null,
    val firmware: String? = null,
    val lastSyncMs: Long = 0L,
    val isSyncing: Boolean = false,
    val watchFace: SensorData.WatchFaceInfo? = null,
    val upload: WatchFaceUploadState = WatchFaceUploadState.Idle,
    /** The face file held for upload, also after an upload finished. */
    val chosenFace: FaceFile? = null,
    /** Negotiated ATT MTU; sizes the upload time estimate. */
    val mtu: Int = Ls05Protocol.DEFAULT_MTU,
    val alarms: List<AlarmSlot> = emptyList(),
    /** The last few frames the watch sent while an upload ran. */
    val uploadFrames: List<String> = emptyList(),
    /** Connected to an LS05-1, the only watch that can be rung from here. */
    val canFindWatch: Boolean = false,
    val ringing: Boolean = false
)

@HiltViewModel
class WatchViewModel @Inject constructor(
    private val repository: SensorRepository,
    settings: SettingsRepository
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
        val gained = batteryGainedSince(history, LocalDate.now().startMillis())
        BatteryInfo(percent, latest?.timestamp, drain, batteryTimeLeftText(percent, drain), gained)
    }.flowOn(Dispatchers.Default)

    private val details = combine(
        repository.firmwareVersion,
        repository.lastSyncMs,
        repository.isSyncing,
        settings.alarms
    ) { firmware, lastSync, syncing, alarms -> Details(firmware, lastSync, syncing, alarms) }

    private val face = combine(
        repository.watchFaceInfo,
        repository.watchFaceUploadState,
        repository.watchFaceUploadFrames,
        repository.watchFaceChosen,
        repository.mtu
    ) { info, upload, frames, chosen, mtu -> Face(info, upload, frames, chosen, mtu) }

    private val ringing = MutableStateFlow(false)
    private var ringJob: Job? = null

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
            gainedToday = b.gained,
            timeLeft = b.timeLeft,
            firmware = d.firmware,
            lastSyncMs = d.lastSyncMs,
            isSyncing = d.isSyncing,
            alarms = d.alarms,
            watchFace = f.info,
            upload = f.upload,
            chosenFace = f.chosen,
            mtu = f.mtu,
            uploadFrames = f.frames
        )
    }.combine(ringing) { ui, ring ->
        ui.copy(
            canFindWatch = ui.connection is ConnectionState.Connected && repository.watchModel.value == WatchModel.LS05_1,
            ringing = ring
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
    fun chooseWatchFaceFile(name: String, bytes: ByteArray) {
        viewModelScope.launch(Dispatchers.Default) { repository.chooseWatchFaceFile(name, bytes) }
    }
    fun clearWatchFaceUpload() = repository.clearWatchFaceUpload()
    fun startWatchFaceUpload() = repository.startWatchFaceUpload()
    fun cancelWatchFaceUpload() = repository.cancelWatchFaceUpload()
    fun findWatch() {
        repository.findWatch(true)
        ringing.value = true
        ringJob?.cancel()
        ringJob = viewModelScope.launch {
            delay(FIND_WATCH_MAX_MS)
            stopFindWatch()
        }
    }

    fun stopFindWatch() {
        ringJob?.cancel()
        ringJob = null
        ringing.value = false
        repository.findWatch(false)
    }

    fun connect() = repository.connectSaved()
    fun disconnect() = repository.disconnect()
    fun forget() = repository.forgetDevice()

    private data class Details(val firmware: String?, val lastSyncMs: Long, val isSyncing: Boolean, val alarms: List<AlarmSlot>)
    private data class Face(
        val info: SensorData.WatchFaceInfo?,
        val upload: WatchFaceUploadState,
        val frames: List<String>,
        val chosen: FaceFile?,
        val mtu: Int
    )
    private data class BatteryInfo(val percent: Int?, val at: Long?, val drain: Float?, val timeLeft: String?, val gained: Int)

    private companion object {
        /** Two weeks of readings is enough to average the drain without the first days dominating. */
        const val FIND_WATCH_MAX_MS = 30_000L
        const val HISTORY_MS = 14L * 24 * 60 * 60 * 1000
    }
}
