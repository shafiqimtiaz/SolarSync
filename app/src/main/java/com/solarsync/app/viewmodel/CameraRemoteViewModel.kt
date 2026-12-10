package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.SensorData
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Camera remote: turns a shutter press from the watch (0x0E 0x02) into a capture request while the
 * camera screen is open. The screen also has its own shutter button and does the capture itself.
 */
@HiltViewModel
class CameraRemoteViewModel @Inject constructor(repository: SensorRepository) : ViewModel() {

    private val _shutterRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    /** One item per shutter press, from the watch or from the button on the screen. */
    val shutterRequests = _shutterRequests.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.watchActions
                .filter { it.kind == SensorData.WatchAction.Kind.CAMERA_SHUTTER }
                .collect { _shutterRequests.tryEmit(Unit) }
        }
    }

    fun shutter() {
        _shutterRequests.tryEmit(Unit)
    }
}
