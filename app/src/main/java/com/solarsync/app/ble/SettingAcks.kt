package com.solarsync.app.ble

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** LS05-1 settings whose effect on the watch is not documented, so the app checks that the watch answers. */
enum class WatchSetting { PROFILE, DISPLAY, HEART_RATE, SEDENTARY, DND }

enum class AckState { SENDING, CONFIRMED, NO_REPLY }

/**
 * The setting a 6002 frame acknowledges: the watch echoes the command byte. `18 03`/`18 04` are heart-rate
 * readings, not the `18 01`/`18 02` echo, so they confirm nothing.
 */
fun ackedSetting(frame: ByteArray): WatchSetting? {
    if (frame.isEmpty()) return null
    return when (frame[0].toInt() and 0xFF) {
        0x05 -> WatchSetting.PROFILE
        0x01 -> WatchSetting.DISPLAY
        0x18 -> if (frame.size >= 2 && (frame[1].toInt() == 0x01 || frame[1].toInt() == 0x02)) WatchSetting.HEART_RATE else null
        0x14 -> WatchSetting.SEDENTARY
        0x15 -> WatchSetting.DND
        else -> null
    }
}

/**
 * Sends a setting and waits for the watch's echo; without one it sends once more, then marks the
 * setting [AckState.NO_REPLY]. A newer send of the same setting replaces the one in flight.
 */
class SettingAcks(
    private val scope: CoroutineScope,
    private val timeoutMs: Long = 2_000,
    private val attempts: Int = 2
) {
    private val _state = MutableStateFlow<Map<WatchSetting, AckState>>(emptyMap())
    val state: StateFlow<Map<WatchSetting, AckState>> = _state.asStateFlow()

    private val echoes = MutableSharedFlow<WatchSetting>(extraBufferCapacity = 16)
    private val jobs = HashMap<WatchSetting, Job>()

    @Synchronized
    fun send(setting: WatchSetting, write: () -> Unit) {
        jobs.remove(setting)?.cancel()
        _state.update { it + (setting to AckState.SENDING) }
        jobs[setting] = scope.launch {
            repeat(attempts) {
                // Listen before writing so a fast echo is not missed.
                val echo = withTimeoutOrNull(timeoutMs) { echoes.onSubscription { write() }.first { it == setting } }
                if (echo != null) {
                    _state.update { it + (setting to AckState.CONFIRMED) }
                    return@launch
                }
            }
            _state.update { it + (setting to AckState.NO_REPLY) }
        }
    }

    fun onFrame(frame: ByteArray) {
        ackedSetting(frame)?.let { echoes.tryEmit(it) }
    }

    @Synchronized
    fun reset() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        _state.value = emptyMap()
    }
}
