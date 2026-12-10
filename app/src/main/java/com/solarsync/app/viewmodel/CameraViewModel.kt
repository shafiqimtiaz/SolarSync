package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import com.solarsync.app.ble.SensorData
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
class CameraViewModel @Inject constructor(repository: SensorRepository) : ViewModel() {

    /** The watch's shutter button; nothing is buffered, so presses while the camera screen is closed are dropped. */
    val shutter: Flow<Unit> = repository.watchActions
        .filter { it.kind == SensorData.WatchAction.Kind.CAMERA_SHUTTER }
        .map { }
}
