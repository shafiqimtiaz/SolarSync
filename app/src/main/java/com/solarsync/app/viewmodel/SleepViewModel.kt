package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.domain.SleepDecoder
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class SleepViewModel @Inject constructor(private val repository: SensorRepository) : ViewModel() {

    /** Raw captured LS05-1 sleep frames (0x1D/0x1E), newest first. */
    val frames: StateFlow<List<SleepFrameEntity>> = repository.sleepFrames
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val frameCount: StateFlow<Int> = repository.sleepFrameCount
        .stateIn(viewModelScope, WhileUiSubscribed, 0)

    /** Nights decoded from the last 30 days of frames, oldest first. */
    val nights: StateFlow<List<SleepNight>> = repository.sleepFramesSince(System.currentTimeMillis() - DECODE_WINDOW_MS)
        .map { SleepDecoder.decodeNights(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val canFetch: StateFlow<Boolean> =
        combine(repository.connectionState, repository.watchModel) { state, model ->
            state is ConnectionState.Connected && model == WatchModel.LS05_1
        }.stateIn(viewModelScope, WhileUiSubscribed, false)

    fun fetchFromWatch() = repository.requestSleepHistory()

    private companion object {
        const val DECODE_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
    }
}
