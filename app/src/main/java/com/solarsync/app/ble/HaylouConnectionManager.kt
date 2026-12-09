package com.solarsync.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Owns the GATT connection to the watch. Every BLE call here is guarded: [hasBluetoothConnectPermission] is
 * checked before connecting and a [SecurityException] from any call (permission revoked while running)
 * ends in [ConnectionState.Error], never a crash. Hence the lint suppression for the permission check.
 */
@SuppressLint("MissingPermission")
class HaylouConnectionManager(private val context: Context) {

    companion object {
        private const val TAG = "HaylouConnectionManager"

        val SERVICE_GENERAL: UUID = UUID.fromString("000055ff-0000-1000-8000-00805f9b34fb")
        val CHAR_GENERAL_WRITE: UUID = UUID.fromString("000033f1-0000-1000-8000-00805f9b34fb")
        val CHAR_GENERAL_NOTIFY: UUID = UUID.fromString("000033f2-0000-1000-8000-00805f9b34fb")

        val SERVICE_DATA: UUID = UUID.fromString("000060ff-0000-1000-8000-00805f9b34fb")
        val CHAR_DATA_WRITE: UUID = UUID.fromString("00006001-0000-1000-8000-00805f9b34fb")
        val CHAR_DATA_NOTIFY: UUID = UUID.fromString("00006002-0000-1000-8000-00805f9b34fb")

        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val PREFS_NAME = "solarsync_prefs"
        private const val PREF_ADDRESS = "saved_device_address"
        private const val PREF_NAME = "saved_device_name"

        private const val BASE_BACKOFF_MS = 2_000L
        private const val MAX_BACKOFF_MS = 60_000L
        private const val OP_TIMEOUT_MS = 5_000L
        private const val PERMISSION_MESSAGE = "Bluetooth permission is required — allow Nearby devices in app settings"

        // Command ids used for outgoing requests
        const val CMD_PAIRING: Int = 0x20
        const val CMD_BATTERY: Int = 0xA2
        const val CMD_FIRMWARE: Int = 0xA1
        const val CMD_SET_TIME: Int = 0x04
        const val CMD_GET_STEP_HISTORY: Int = 0xB2
        const val CMD_HR_HISTORY: Int = 0x18
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    private val scanner get() = bluetoothAdapter?.bluetoothLeScanner

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var generalWriteChar: BluetoothGattCharacteristic? = null
    @Volatile private var generalNotifyChar: BluetoothGattCharacteristic? = null
    @Volatile private var dataWriteChar: BluetoothGattCharacteristic? = null
    @Volatile private var dataNotifyChar: BluetoothGattCharacteristic? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    // GATT callbacks arrive on Binder threads, so packet parsing and these emissions never touch the main
    // thread. Collectors (repository, service) hop to their own dispatchers.
    private val _sensorData = MutableSharedFlow<SensorData>(extraBufferCapacity = 512)
    val sensorData: SharedFlow<SensorData> = _sensorData.asSharedFlow()

    /** Every received packet (all characteristics), for the raw_packets table. */
    private val _rawPackets = MutableSharedFlow<RawPacket>(extraBufferCapacity = 512)
    val rawPackets: SharedFlow<RawPacket> = _rawPackets.asSharedFlow()

    private val _silentMode = MutableStateFlow<Boolean?>(null)
    /** True when the watch's silent mode is on; null until the watch reports it. */
    val silentMode: StateFlow<Boolean?> = _silentMode.asStateFlow()

    private val _firmwareVersion = MutableStateFlow<String?>(null)
    val firmwareVersion: StateFlow<String?> = _firmwareVersion.asStateFlow()

    private val _batteryLevel = MutableStateFlow<Int?>(null)
    val batteryLevel: StateFlow<Int?> = _batteryLevel.asStateFlow()

    // ---- Device picker / saved device ----

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _savedDevice = MutableStateFlow(loadSavedDevice())
    val savedDevice: StateFlow<SavedDevice?> = _savedDevice.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<ScannedDevice>> = _discoveredDevices.asStateFlow()

    // ---- Protocol inspector ----

    val debugLog = BleDebugLog()

    private val _servicesDump = MutableStateFlow("")
    val servicesDump: StateFlow<String> = _servicesDump.asStateFlow()

    private val _writableCharacteristics = MutableStateFlow<List<GattCharInfo>>(emptyList())
    val writableCharacteristics: StateFlow<List<GattCharInfo>> = _writableCharacteristics.asStateFlow()

    // Timers and reconnects run on Default; GATT state is only touched through volatile fields and flows.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Connection job failed", e) }
    )

    @Volatile private var isScanning = false
    @Volatile private var activeScanCallback: ScanCallback? = null

    private val bluetoothOnEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits each time the Bluetooth adapter is switched on (the repository reconnects if auto-connect is on). */
    val bluetoothTurnedOn: SharedFlow<Unit> = bluetoothOnEvents.asSharedFlow()

    // Reconnect state
    private val connectGeneration = AtomicInteger(0)
    @Volatile private var userDisconnected = false
    /** True after an explicit disconnect() until the next connect; auto-connect respects it. */
    val isUserDisconnected: Boolean get() = userDisconnected
    @Volatile private var reconnectAttempt = 0
    @Volatile private var reconnectJob: Job? = null

    // GATT operation queue (Android allows only one outstanding GATT operation)
    private sealed class GattOp {
        /** [action] is the user-level trigger ("sync", "manual send", ...) for the packet capture log. */
        class Write(val characteristic: BluetoothGattCharacteristic, val data: ByteArray, val action: String? = null) : GattOp()
        class EnableNotify(val characteristic: BluetoothGattCharacteristic) : GattOp()
    }

    private val opLock = Any()
    private val opQueue = ArrayDeque<GattOp>()
    private var opInFlight = false
    private var opToken = 0

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onBluetoothOff()
                BluetoothAdapter.STATE_ON -> onBluetoothOn()
            }
        }
    }

    init {
        if (bluetoothAdapter?.isEnabled == false) _connectionState.value = ConnectionState.BluetoothOff
        // The singleton lives as long as the process, so this receiver is never unregistered.
        ContextCompat.registerReceiver(
            context, bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    /** Adapter switched off: stop everything, including the reconnect loop. The saved watch is kept. */
    private fun onBluetoothOff() {
        debugLog.info("Bluetooth turned off")
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempt = 0
        connectGeneration.incrementAndGet() // late GATT callbacks of the old connection are ignored
        stopScan()
        cleanUp()
        _connectionState.value = ConnectionState.BluetoothOff
    }

    private fun onBluetoothOn() {
        debugLog.info("Bluetooth turned on")
        if (_connectionState.value is ConnectionState.BluetoothOff) _connectionState.value = ConnectionState.Disconnected
        bluetoothOnEvents.tryEmit(Unit)
    }

    /** A BLE call failed because the permission was revoked while we were running. */
    private fun onSecurityException(e: SecurityException) {
        Log.w(TAG, "Bluetooth permission missing", e)
        debugLog.info("Bluetooth permission error: ${e.message}")
        connectGeneration.incrementAndGet()
        reconnectJob?.cancel()
        reconnectJob = null
        isScanning = false
        activeScanCallback = null
        cleanUp()
        _connectionState.value = ConnectionState.Error(PERMISSION_MESSAGE)
    }

    private fun loadSavedDevice(): SavedDevice? {
        val address = prefs.getString(PREF_ADDRESS, null) ?: return null
        return SavedDevice(address, prefs.getString(PREF_NAME, null))
    }

    private fun saveDevice(address: String, name: String?) {
        prefs.edit().putString(PREF_ADDRESS, address).putString(PREF_NAME, name).apply()
        _savedDevice.value = SavedDevice(address, name)
    }

    /** Forget the saved watch (also cancels any connection or reconnect attempts). */
    fun forgetDevice() {
        disconnect()
        prefs.edit().remove(PREF_ADDRESS).remove(PREF_NAME).apply()
        _savedDevice.value = null
    }

    /** Connect straight to the saved watch without scanning. */
    fun connectSaved() {
        val saved = _savedDevice.value ?: return
        stopScan()
        userDisconnected = false
        reconnectAttempt = 0
        reconnectJob?.cancel()
        connectToAddress(saved.address)
    }

    /** Called when the user taps a device in the picker. */
    fun connectToDevice(address: String, name: String?) {
        stopScan()
        saveDevice(address, name)
        connectSaved()
    }

    /** Bonded and GATT-connected devices; a paired watch usually doesn't advertise. */
    @SuppressLint("MissingPermission")
    private fun seedKnownDevices(): List<ScannedDevice> {
        val found = LinkedHashMap<String, ScannedDevice>()
        try {
            bluetoothAdapter?.bondedDevices?.forEach { d ->
                if (d.type == BluetoothDevice.DEVICE_TYPE_CLASSIC) return@forEach
                found[d.address] = ScannedDevice(d.name, d.address, null, ScannedDevice.Source.PAIRED)
            }
            bluetoothManager.getConnectedDevices(BluetoothProfile.GATT).forEach { d ->
                found[d.address] = ScannedDevice(d.name ?: found[d.address]?.name, d.address, null, ScannedDevice.Source.CONNECTED)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot list paired/connected devices without permission", e)
        }
        return found.values.toList()
    }

    fun startScan() {
        if (isScanning) return
        val bleScanner = scanner
        if (bleScanner == null) {
            _connectionState.value = ConnectionState.Error("Bluetooth LE scanning is unavailable")
            return
        }
        if (bluetoothAdapter?.isEnabled == false) {
            _connectionState.value = ConnectionState.BluetoothOff
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
        ) {
            _connectionState.value = ConnectionState.Error(PERMISSION_MESSAGE)
            return
        }
        isScanning = true
        _discoveredDevices.value = seedKnownDevices()
        _connectionState.value = ConnectionState.Scanning

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val address = result.device.address ?: return
                val name = result.scanRecord?.deviceName ?: try {
                    result.device.name
                } catch (e: SecurityException) {
                    null
                }
                _discoveredDevices.update { list ->
                    val index = list.indexOfFirst { it.address == address }
                    if (index >= 0) {
                        val old = list[index]
                        val merged = old.copy(name = name ?: old.name, rssi = result.rssi)
                        list.toMutableList().also { it[index] = merged }
                    } else {
                        list + ScannedDevice(name, address, result.rssi)
                    }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                activeScanCallback = null
                isScanning = false
                _connectionState.value = ConnectionState.Error("Scan failed: $errorCode")
            }
        }
        activeScanCallback = callback
        try {
            bleScanner.startScan(null, settings, callback)
        } catch (e: SecurityException) {
            activeScanCallback = null
            isScanning = false
            _connectionState.value = ConnectionState.Error("Bluetooth scan permission is required")
            return
        }

        // Timeout after 30s; stopScan must receive the callback used to start the scan.
        scope.launch {
            delay(30_000)
            if (isScanning && activeScanCallback === callback) {
                try {
                    bleScanner.stopScan(callback)
                } catch (e: SecurityException) {
                    Log.w(TAG, "stopScan without permission", e)
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "stopScan while Bluetooth is off", e)
                }
                activeScanCallback = null
                isScanning = false
                // Keep the found list so the user can still pick a device.
                _connectionState.value = if (_discoveredDevices.value.isEmpty()) {
                    ConnectionState.Error("Scan timeout — no watch found")
                } else {
                    ConnectionState.Disconnected
                }
            }
        }
    }

    /** Stop an active scan (e.g. when the picker is dismissed). Keeps the found list. */
    fun stopScan() {
        val callback = activeScanCallback
        if (callback != null) {
            try {
                scanner?.stopScan(callback)
            } catch (e: SecurityException) {
                Log.w(TAG, "stopScan without permission", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "stopScan while Bluetooth is off", e)
            }
        }
        activeScanCallback = null
        if (isScanning) {
            isScanning = false
            if (_connectionState.value is ConnectionState.Scanning) {
                _connectionState.value = ConnectionState.Disconnected
            }
        }
    }

    private fun connectToAddress(address: String) {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _connectionState.value = ConnectionState.Error("Bluetooth is unavailable")
            return
        }
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            _connectionState.value = ConnectionState.Error("Invalid device address: $address")
            return
        }
        connect(device)
    }

    private fun connect(device: BluetoothDevice) {
        cleanUp()
        if (bluetoothAdapter?.isEnabled == false) {
            _connectionState.value = ConnectionState.BluetoothOff
            return
        }
        if (!hasBluetoothConnectPermission(context)) {
            _connectionState.value = ConnectionState.Error(PERMISSION_MESSAGE)
            return
        }
        val generation = connectGeneration.incrementAndGet()
        val attempt = reconnectAttempt
        if (attempt == 0) {
            _connectionState.value = ConnectionState.Connecting
        }
        debugLog.info("Connecting to ${device.address} (attempt ${attempt + 1})")

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (generation != connectGeneration.get()) return
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        Log.d(TAG, "Connected, discovering services...")
                        debugLog.info("Connected (status=$status), discovering services")
                        try {
                            gatt.discoverServices()
                        } catch (e: SecurityException) {
                            onSecurityException(e)
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        debugLog.info("Disconnected (status=$status)")
                        cleanUp()
                        if (userDisconnected) {
                            _connectionState.value = ConnectionState.Disconnected
                        } else {
                            scheduleReconnect()
                        }
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (generation != connectGeneration.get()) return
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    debugLog.info("Service discovery failed: $status")
                    // Dropping the link makes onConnectionStateChange schedule a reconnect.
                    try {
                        gatt.disconnect()
                    } catch (e: SecurityException) {
                        onSecurityException(e)
                    }
                    return
                }
                reconnectAttempt = 0

                try {
                    dumpServices(gatt)
                } catch (e: SecurityException) {
                    onSecurityException(e)
                    return
                }

                // General service
                val generalService = gatt.getService(SERVICE_GENERAL)
                generalWriteChar = generalService?.getCharacteristic(CHAR_GENERAL_WRITE)
                generalNotifyChar = generalService?.getCharacteristic(CHAR_GENERAL_NOTIFY)

                // Data service
                val dataService = gatt.getService(SERVICE_DATA)
                dataWriteChar = dataService?.getCharacteristic(CHAR_DATA_WRITE)
                dataNotifyChar = dataService?.getCharacteristic(CHAR_DATA_NOTIFY)

                // Enable notifications on every notifiable/indicatable characteristic
                gatt.services.forEach { service ->
                    service.characteristics.forEach { characteristic ->
                        val props = characteristic.properties
                        if ((props and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                                    BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
                        ) {
                            enqueue(GattOp.EnableNotify(characteristic))
                        }
                    }
                }

                if (generalWriteChar == null || generalNotifyChar == null) {
                    debugLog.info("Known service 55ff not found - connected, unknown protocol")
                    _connectionState.value = ConnectionState.ConnectedUnknownProtocol
                    return
                }

                _connectionState.value = ConnectionState.Connected
                // Auto-sync after connection (the GATT queue runs these after the CCCD writes)
                syncTime()
                requestBattery()
                requestFirmware()
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.w(TAG, "Write failed for ${characteristic.uuid}: $status")
                    debugLog.info("Write failed for ${shortUuid(characteristic.uuid)}: status=$status")
                }
                onOperationComplete()
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    debugLog.info("Descriptor write failed for ${shortUuid(descriptor.characteristic.uuid)}: status=$status")
                }
                onOperationComplete()
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                val data = characteristic.value ?: return
                debugLog.rx(characteristic.service?.uuid, characteristic.uuid, data, characteristic.instanceId)
                handleIncomingData(characteristic.uuid, data)
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                debugLog.rx(characteristic.service?.uuid, characteristic.uuid, value, characteristic.instanceId)
                handleIncomingData(characteristic.uuid, value)
            }
        }

        try {
            val newGatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            gatt = newGatt
            if (newGatt == null) _connectionState.value = ConnectionState.Error("Could not start the connection")
        } catch (e: SecurityException) {
            onSecurityException(e)
        }
    }

    private fun scheduleReconnect() {
        if (bluetoothAdapter?.isEnabled == false) {
            _connectionState.value = ConnectionState.BluetoothOff
            return
        }
        val saved = _savedDevice.value
        if (saved == null) {
            _connectionState.value = ConnectionState.Disconnected
            return
        }
        val attempt = reconnectAttempt + 1
        reconnectAttempt = attempt
        _connectionState.value = ConnectionState.Reconnecting(attempt)

        val delayMs = minOf(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl minOf(attempt - 1, 10))
        debugLog.info("Reconnecting in ${delayMs / 1000}s (attempt $attempt)")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!userDisconnected) {
                connectToAddress(saved.address)
            }
        }
    }

    private fun dumpServices(gatt: BluetoothGatt) {
        val sb = StringBuilder()
        val writable = mutableListOf<GattCharInfo>()
        gatt.services.forEach { service ->
            sb.append("Service ").append(service.uuid).append('\n')
            service.characteristics.forEach { c ->
                sb.append("  Char ").append(c.uuid)
                    .append("  [").append(describeProperties(c.properties)).append("]\n")
                if ((c.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                ) {
                    writable.add(GattCharInfo(service.uuid, c.uuid, c.properties))
                }
            }
        }
        val dump = sb.toString().trimEnd()
        _servicesDump.value = dump
        _writableCharacteristics.value = writable
        debugLog.info("Services discovered:")
        dump.lines().forEach { debugLog.info(it) }
    }

    // ---- GATT operation queue ----

    private fun enqueue(op: GattOp) {
        synchronized(opLock) { opQueue.addLast(op) }
        drainQueue()
    }

    private fun drainQueue() {
        while (true) {
            var token = 0
            val op: GattOp? = synchronized(opLock) {
                if (opInFlight) {
                    null
                } else {
                    val next = opQueue.removeFirstOrNull()
                    if (next != null) {
                        opInFlight = true
                        opToken++
                        token = opToken
                    }
                    next
                }
            }
            if (op == null) return

            val started = try {
                execute(op)
            } catch (e: SecurityException) {
                onSecurityException(e)
                false
            } catch (e: Exception) {
                Log.w(TAG, "GATT operation threw", e)
                false
            }
            if (started) {
                // Watchdog: if the completion callback never arrives, don't stall the queue forever.
                scope.launch {
                    delay(OP_TIMEOUT_MS)
                    val stalled = synchronized(opLock) {
                        if (opInFlight && opToken == token) {
                            opInFlight = false
                            true
                        } else {
                            false
                        }
                    }
                    if (stalled) {
                        debugLog.info("GATT operation timed out")
                        drainQueue()
                    }
                }
                return
            }
            synchronized(opLock) { opInFlight = false }
        }
    }

    private fun onOperationComplete() {
        synchronized(opLock) { opInFlight = false }
        drainQueue()
    }

    @Suppress("DEPRECATION")
    private fun execute(op: GattOp): Boolean {
        val g = gatt ?: return false
        return when (op) {
            is GattOp.Write -> {
                val c = op.characteristic
                val writeType = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) == 0 &&
                    (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                ) {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                }
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeCharacteristic(c, op.data, writeType) == BluetoothStatusCodes.SUCCESS
                } else {
                    c.value = op.data
                    c.writeType = writeType
                    g.writeCharacteristic(c)
                }
                if (ok) {
                    debugLog.tx(c.service?.uuid, c.uuid, op.data, c.instanceId, op.action)
                } else {
                    debugLog.info("TX failed to start on ${shortUuid(c.uuid)}: ${op.data.toSpacedHex()}")
                }
                ok
            }
            is GattOp.EnableNotify -> {
                val c = op.characteristic
                g.setCharacteristicNotification(c, true)
                val descriptor = c.getDescriptor(CCCD_UUID)
                if (descriptor == null) {
                    debugLog.info("No CCCD on ${shortUuid(c.uuid)}, cannot enable notifications")
                    return false
                }
                val value = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
                } else {
                    descriptor.value = value
                    g.writeDescriptor(descriptor)
                }
                debugLog.info("Enable notifications on ${shortUuid(c.uuid)}: ${if (ok) "requested" else "failed to start"}")
                ok
            }
        }
    }

    /** Send raw bytes to any discovered writable characteristic (Debug screen). */
    fun sendRaw(info: GattCharInfo, data: ByteArray): Boolean {
        val c = gatt?.getService(info.serviceUuid)?.getCharacteristic(info.uuid) ?: return false
        writeChunked(c, data, "manual send")
        return true
    }

    private fun handleIncomingData(charUuid: UUID, data: ByteArray) {
        if (data.isEmpty()) return

        val parsed = when (charUuid) {
            CHAR_GENERAL_NOTIFY -> LsProtocol.parseGeneral(data)
            CHAR_DATA_NOTIFY -> LsProtocol.parseData(data)
            else -> null
        }
        _rawPackets.tryEmit(RawPacket(System.currentTimeMillis(), shortUuid(charUuid), data.toSpacedHex(), parsed != null))
        parsed?.forEach { event ->
            when (event) {
                is SensorData.Battery -> _batteryLevel.value = event.percent
                is SensorData.SilentMode -> _silentMode.value = event.enabled
                is SensorData.Firmware -> _firmwareVersion.value = event.version
                else -> Unit
            }
            _sensorData.tryEmit(event)
        }
    }

    // ---- Public command API ----

    fun syncTime() {
        val cal = java.util.Calendar.getInstance()
        val year = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH) + 1
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val min = cal.get(java.util.Calendar.MINUTE)
        val sec = cal.get(java.util.Calendar.SECOND)

        val fixed = ByteArray(8)
        fixed[0] = CMD_SET_TIME.toByte()
        val bb = ByteBuffer.wrap(fixed).order(ByteOrder.BIG_ENDIAN)
        bb.position(1)
        bb.putShort(year.toShort())
        bb.put(month.toByte())
        bb.put(day.toByte())
        bb.put(hour.toByte())
        bb.put(min.toByte())
        bb.put(sec.toByte())

        writeToGeneral(fixed, "time sync")
    }

    fun requestBattery() {
        writeToGeneral(byteArrayOf(CMD_BATTERY.toByte()), "battery")
    }

    fun requestFirmware() {
        writeToGeneral(byteArrayOf(CMD_FIRMWARE.toByte()), "firmware")
    }

    fun requestStepHistory() {
        val payload = byteArrayOf(
            CMD_GET_STEP_HISTORY.toByte(),
            0x03,
            0x01
        )
        writeToGeneral(payload, "step history")
    }

    fun requestHrHistory() {
        val payload = byteArrayOf(
            CMD_HR_HISTORY.toByte(),
            0xFA.toByte()
        )
        writeToData(payload, "heart-rate history")
    }

    fun setHeartRateMonitoring(enabled: Boolean) {
        writeToData(LsProtocol.buildHeartRateMonitoring(enabled), "heart-rate monitoring")
    }

    fun setDisplayFormat(metric: Boolean, is24h: Boolean) {
        writeToGeneral(LsProtocol.buildDisplayFormat(metric, is24h), "display format")
    }

    fun setUserInfo(
        heightCm: Int, weightKg: Int, screenTimeoutSec: Int, stepGoal: Int,
        liftWrist: Boolean, age: Int, gender: Gender
    ) {
        writeToGeneral(LsProtocol.buildUserInfo(heightCm, weightKg, screenTimeoutSec, stepGoal, liftWrist, age, gender), "user info")
    }

    fun setWeather(forecast: WeatherForecast) {
        LsProtocol.buildWeather(forecast).forEach { writeToGeneral(it, "weather") }
    }

    /** Send a notification-style alert to the watch. Returns false if not connected. */
    fun sendAlert(type: Int, text: String): Boolean {
        if (generalWriteChar == null || gatt == null) return false
        LsProtocol.buildAlert(type, text).forEach { writeToGeneral(it, "notification") }
        return true
    }

    fun pair(key: ByteArray = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())) {
        val payload = ByteArray(6)
        payload[0] = CMD_PAIRING.toByte()
        payload[1] = 0x02 // request pair
        System.arraycopy(key, 0, payload, 2, 4)
        writeToGeneral(payload, "pairing")
    }

    fun disconnect() {
        userDisconnected = true
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null
        connectGeneration.incrementAndGet()
        stopScan()
        try {
            gatt?.disconnect()
        } catch (e: SecurityException) {
            Log.w(TAG, "disconnect without permission", e)
        }
        cleanUp()
        _connectionState.value = ConnectionState.Disconnected
    }

    private fun cleanUp() {
        try {
            gatt?.close()
        } catch (e: SecurityException) {
            Log.w(TAG, "close without permission", e)
        }
        gatt = null
        generalWriteChar = null
        generalNotifyChar = null
        dataWriteChar = null
        dataNotifyChar = null
        synchronized(opLock) {
            opQueue.clear()
            opInFlight = false
            opToken++
        }
        _writableCharacteristics.value = emptyList()
    }

    private fun writeToGeneral(payload: ByteArray, action: String? = null): Boolean {
        return writeChunked(generalWriteChar, payload, action)
    }

    private fun writeToData(payload: ByteArray, action: String? = null): Boolean {
        return writeChunked(dataWriteChar, payload, action)
    }

    private fun writeChunked(char: BluetoothGattCharacteristic?, payload: ByteArray, action: String? = null): Boolean {
        if (char == null || gatt == null) {
            Log.w(TAG, "Cannot write — characteristic or GATT is null")
            return false
        }

        if (payload.size <= LsProtocol.MAX_WRITE_SIZE) {
            enqueue(GattOp.Write(char, payload, action))
        } else {
            var offset = 0
            while (offset < payload.size) {
                val end = minOf(offset + LsProtocol.MAX_WRITE_SIZE, payload.size)
                enqueue(GattOp.Write(char, payload.copyOfRange(offset, end), action))
                offset = end
            }
        }
        return true
    }

    sealed class ConnectionState {
        object Disconnected : ConnectionState()
        object Scanning : ConnectionState()
        object Connecting : ConnectionState()
        object Connected : ConnectionState()
        /** Bluetooth is switched off; the saved watch is reconnected when it comes back on. */
        object BluetoothOff : ConnectionState()
        /** Connected, but the known 000055ff service was not found. */
        object ConnectedUnknownProtocol : ConnectionState()
        data class Reconnecting(val attempt: Int) : ConnectionState()
        data class Error(val message: String) : ConnectionState()
    }

    data class RawPacket(val timestamp: Long, val characteristic: String, val hex: String, val decoded: Boolean)
}
