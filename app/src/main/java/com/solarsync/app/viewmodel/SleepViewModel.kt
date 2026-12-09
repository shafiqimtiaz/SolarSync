package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class SleepViewModel @Inject constructor(repository: SensorRepository) : ViewModel() {

    /** Raw captured LS05-1 sleep frames (0x1D/0x1E), newest first. Layout NOT decoded yet. */
    val frames: StateFlow<List<SleepFrameEntity>> = repository.sleepFrames
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val frameCount: StateFlow<Int> = repository.sleepFrameCount
        .stateIn(viewModelScope, WhileUiSubscribed, 0)
}
