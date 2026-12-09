package com.solarsync.app.viewmodel

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.health.AutostartBrand
import com.solarsync.app.health.AutostartHelp
import com.solarsync.app.health.CompanionAssociations
import com.solarsync.app.health.ConnectionHealthMonitor
import com.solarsync.app.health.isValidAddress
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One-off things the screen has to do for the view model. */
sealed interface HealthEvent {
    /** Show Android's "allow this app to manage the watch" dialog. */
    class LaunchAssociation(val sender: IntentSender) : HealthEvent

    class Message(val text: String) : HealthEvent
}

@HiltViewModel
class ConnectionHealthViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val monitor: ConnectionHealthMonitor,
    private val repository: SensorRepository,
    private val companion: CompanionAssociations
) : ViewModel() {

    val items = monitor.items
    val savedDevice = repository.savedDevice
    val brand: AutostartBrand? = AutostartHelp.forManufacturer(Build.MANUFACTURER.orEmpty())

    private val _events = Channel<HealthEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun refresh() = monitor.refresh()

    fun registerWithAndroid() {
        val address = savedDevice.value?.address ?: return
        if (!isValidAddress(address)) {
            _events.trySend(HealthEvent.Message("This watch has no usable Bluetooth address"))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            companion.associate(
                address,
                onPending = { _events.trySend(HealthEvent.LaunchAssociation(it)) },
                onCreated = { onAssociationResult(true) },
                onFailure = { _events.trySend(HealthEvent.Message(it)) }
            )
        }
    }

    /** The association dialog closed: [accepted] when the user allowed it. */
    fun onAssociationResult(accepted: Boolean) {
        val address = savedDevice.value?.address
        if (accepted && address != null) {
            viewModelScope.launch(Dispatchers.IO) { companion.startObserving(address) }
        }
        monitor.refresh()
    }

    /** Starts Bluetooth pairing; the screen refreshes when Android reports the bond change. */
    fun pair() {
        val address = savedDevice.value?.address ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
                val device = adapter?.takeIf { isValidAddress(address) }?.getRemoteDevice(address)
                when {
                    device == null -> _events.trySend(HealthEvent.Message("Bluetooth is not available"))
                    device.bondState == BluetoothDevice.BOND_BONDED -> monitor.refresh()
                    device.bondState == BluetoothDevice.BOND_BONDING -> Unit
                    !device.createBond() -> _events.trySend(HealthEvent.Message("Android could not start pairing. Turn the watch on and keep it close."))
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Pairing needs the Nearby devices permission", e)
                _events.trySend(HealthEvent.Message("Allow Nearby devices first"))
            }
        }
    }

    private companion object {
        const val TAG = "ConnectionHealthVM"
    }
}
