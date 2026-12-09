package com.solarsync.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.Manifest
import android.content.Context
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

        private const val MAX_RECONNECT_ATTEMPTS = 10
        private const val BASE_BACKOFF_MS = 2_000L
        private const val MAX_BACKOFF_MS = 60_000L
        private const val OP_TIMEOUT_MS = 5_000L

        // Command IDs
        const val CMD_PAIRING: Int = 0x20
        const val CMD_RESET: Int = 0x07
        const val CMD_BATTERY: Int = 0xA2
        const val CMD_FIRMWARE: Int = 0xA1
        const val CMD_SET_TIME: Int = 0x04
        const val CMD_SET_DISPLAY_FORMAT: Int = 0x01
        const val CMD_SET_USER_INFO: Int = 0x05
        const val CMD_SET_WEATHER: Int = 0x11
        const val CMD_GET_STEP_HISTORY: Int = 0xB2
        const val CMD_HEART_RATE_LIVE: Int = 0xE5
        const val CMD_HR_HISTORY: Int = 0x18
        const val CMD_STEP_HISTORY_ALT: Int = 0x0A

        const val MAX_WRITE_SIZE = 48
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    private val scanner get() = bluetoothAdapter?.bluetoothLeScanner

    @Volatile private var gatt: BluetoothGatt? = null
    private var generalWriteChar: BluetoothGattCharacteristic? = null
    private var generalNotifyChar: BluetoothGattCharacteristic? = null
    private var dataWriteChar: BluetoothGattCharacteristic? = null
    private var dataNotifyChar: BluetoothGattCharacteristic? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _sensorData = MutableSharedFlow<SensorData>(extraBufferCapacity = 64)
    val sensorData: SharedFlow<SensorData> = _sensorData.asSharedFlow()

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

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var isScanning = false
    private var activeScanCallback: ScanCallback? = null

    // Reconnect state
    private val connectGeneration = AtomicInteger(0)
    @Volatile private var userDisconnected = false
    @Volatile private var reconnectAttempt = 0
    private var reconnectJob: Job? = null

    // GATT operation queue (Android allows only one outstanding GATT operation)
    private sealed class GattOp {
        class Write(val characteristic: BluetoothGattCharacteristic, val data: ByteArray) : GattOp()
        class EnableNotify(val characteristic: BluetoothGattCharacteristic) : GattOp()
    }

    private val opLock = Any()
    private val opQueue = ArrayDeque<GattOp>()
    private var opInFlight = false
    private var opToken = 0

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
            _connectionState.value = ConnectionState.Error("Bluetooth is off")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
        ) {
            _connectionState.value =
                ConnectionState.Error("Bluetooth permission is required — allow Nearby devices in app settings")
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
                val name = result.scanRecord?.deviceName ?: result.device.name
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
                bleScanner.stopScan(callback)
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
                        gatt.discoverServices()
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
                    _connectionState.value = ConnectionState.Error("Service discovery failed: $status")
                    return
                }
                reconnectAttempt = 0

                dumpServices(gatt)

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
                debugLog.rx(characteristic.uuid, data)
                handleIncomingData(characteristic.uuid, data)
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                debugLog.rx(characteristic.uuid, value)
                handleIncomingData(characteristic.uuid, value)
            }
        }

        try {
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, callback)
            }
        } catch (e: SecurityException) {
            _connectionState.value = ConnectionState.Error("Bluetooth connect permission is required")
        }
    }

    private fun scheduleReconnect() {
        val saved = _savedDevice.value
        if (saved == null) {
            _connectionState.value = ConnectionState.Disconnected
            return
        }
        val attempt = reconnectAttempt + 1
        if (attempt > MAX_RECONNECT_ATTEMPTS) {
            reconnectAttempt = 0
            _connectionState.value = ConnectionState.Error("Could not reconnect to the watch")
            return
        }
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
                    debugLog.tx(c.uuid, op.data)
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
        writeChunked(c, data)
        return true
    }

    private fun handleIncomingData(charUuid: UUID, data: ByteArray) {
        if (data.isEmpty()) return

        val cmdId = data[0].toInt() and 0xFF

        when (charUuid) {
            CHAR_GENERAL_NOTIFY -> handleGeneralResponse(cmdId, data)
            CHAR_DATA_NOTIFY -> handleDataResponse(cmdId, data)
        }
    }

    private fun handleGeneralResponse(cmdId: Int, data: ByteArray) {
        when (cmdId) {
            CMD_BATTERY -> {
                if (data.size >= 2) {
                    val level = data[1].toInt() and 0xFF
                    _batteryLevel.value = level
                    _sensorData.tryEmit(SensorData.Battery(level))
                }
            }
            CMD_FIRMWARE -> {
                val fwString = String(data, 1, data.size - 1, Charsets.US_ASCII)
                _sensorData.tryEmit(SensorData.Firmware(fwString))
            }
            CMD_PAIRING -> {
                // Handle pairing responses
                if (data.size >= 3) {
                    val op = data[1].toInt() and 0xFF
                    val status = data[2].toInt() and 0xFF
                    Log.d(TAG, "Pairing response op=$op status=$status")
                }
            }
            CMD_HEART_RATE_LIVE -> {
                if (data.size >= 2) {
                    val subId = data[1].toInt() and 0xFF
                    if (subId == 0x11 && data.size >= 4) {
                        val hr = data[3].toInt() and 0xFF
                        if (hr != 0xFF) {
                            _sensorData.tryEmit(SensorData.HeartRate(hr))
                        }
                    }
                }
            }
            CMD_GET_STEP_HISTORY -> {
                // Step history via general channel
                if (data.size >= 2) {
                    val subId = data[1].toInt() and 0xFF
                    if (subId == 0x03 && data.size >= 16) {
                        parseStepEntry(data)
                    } else if (subId == 0xFD) {
                        Log.d(TAG, "Step history complete (general)")
                    }
                }
            }
        }
    }

    private fun handleDataResponse(cmdId: Int, data: ByteArray) {
        when (cmdId) {
            CMD_HR_HISTORY -> {
                if (data.size >= 2) {
                    val subId = data[1].toInt() and 0xFF
                    if (subId == 0x04 && data.size >= 11) {
                        // Daily summary: year(2) month(1) day(1) hour(1) min(1) max(1) min(1) avg(1)
                        val year = ByteBuffer.wrap(data, 2, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
                        val month = data[4].toInt() and 0xFF
                        val day = data[5].toInt() and 0xFF
                        val hour = data[6].toInt() and 0xFF
                        val minute = data[7].toInt() and 0xFF
                        val maxHr = data[8].toInt() and 0xFF
                        val minHr = data[9].toInt() and 0xFF
                        val avgHr = data[10].toInt() and 0xFF
                        _sensorData.tryEmit(SensorData.HourlyHeartRate(
                            year, month, day, hour, minute, maxHr, minHr, avgHr
                        ))
                    } else if (subId == 0x03 && data.size >= 9) {
                        // 10-min periodic HR
                        val year = ByteBuffer.wrap(data, 2, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
                        val month = data[4].toInt() and 0xFF
                        val day = data[5].toInt() and 0xFF
                        val hour = data[6].toInt() and 0xFF
                        val minute = data[7].toInt() and 0xFF
                        val hr = data[8].toInt() and 0xFF
                        if (hr != 0xFF) {
                            _sensorData.tryEmit(SensorData.HeartRate(hr))
                        }
                    } else if (subId == 0xFD) {
                        Log.d(TAG, "HR history complete")
                    }
                }
            }
            CMD_STEP_HISTORY_ALT -> {
                if (data.size >= 8) {
                    val year = ByteBuffer.wrap(data, 1, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
                    val month = data[3].toInt() and 0xFF
                    val day = data[4].toInt() and 0xFF
                    val hour = data[5].toInt() and 0xFF
                    val minute = data[6].toInt() and 0xFF
                    val steps = data[7].toInt() and 0xFF
                    _sensorData.tryEmit(SensorData.StepCount(year, month, day, hour, minute, steps))
                }
            }
            0x09 -> {
                // Alternative step notification
                if (data.size >= 8) {
                    val year = ByteBuffer.wrap(data, 1, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
                    val month = data[3].toInt() and 0xFF
                    val day = data[4].toInt() and 0xFF
                    val hour = data[5].toInt() and 0xFF
                    val minute = data[6].toInt() and 0xFF
                    val steps = data[7].toInt() and 0xFF
                    _sensorData.tryEmit(SensorData.StepCount(year, month, day, hour, minute, steps))
                }
            }
        }
    }

    private fun parseStepEntry(data: ByteArray) {
        // The walk-step field occupies bytes 16-17.
        if (data.size < 18) return
        val year = ByteBuffer.wrap(data, 1, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
        val month = data[3].toInt() and 0xFF
        val day = data[4].toInt() and 0xFF
        val hour = data[5].toInt() and 0xFF
        val totalSteps = ByteBuffer.wrap(data, 6, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
        val runSteps = ByteBuffer.wrap(data, 11, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
        val walkSteps = ByteBuffer.wrap(data, 16, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()
        _sensorData.tryEmit(SensorData.StepHistory(year, month, day, hour, totalSteps, runSteps, walkSteps))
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

        writeToGeneral(fixed)
    }

    fun requestBattery() {
        writeToGeneral(byteArrayOf(CMD_BATTERY.toByte()))
    }

    fun requestFirmware() {
        writeToGeneral(byteArrayOf(CMD_FIRMWARE.toByte()))
    }

    fun requestStepHistory() {
        val payload = byteArrayOf(
            CMD_GET_STEP_HISTORY.toByte(),
            0x03,
            0x01
        )
        writeToGeneral(payload)
    }

    fun requestHrHistory() {
        val payload = byteArrayOf(
            CMD_HR_HISTORY.toByte(),
            0xFA.toByte()
        )
        writeToData(payload)
    }

    fun enableHeartRate(enable: Boolean) {
        val subId = if (enable) 0x01 else 0x02
        val payload = byteArrayOf(CMD_HR_HISTORY.toByte(), subId.toByte())
        writeToData(payload)
    }

    fun setDisplayFormat(distanceMetric: Boolean, time24h: Boolean) {
        val dist = if (distanceMetric) 0x01 else 0x02
        val time = if (time24h) 0x01 else 0x02
        writeToGeneral(byteArrayOf(CMD_SET_DISPLAY_FORMAT.toByte(), dist.toByte(), time.toByte()))
    }

    fun pair(key: ByteArray = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())) {
        val payload = ByteArray(6)
        payload[0] = CMD_PAIRING.toByte()
        payload[1] = 0x02 // request pair
        System.arraycopy(key, 0, payload, 2, 4)
        writeToGeneral(payload)
    }

    fun disconnect() {
        userDisconnected = true
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null
        connectGeneration.incrementAndGet()
        stopScan()
        gatt?.disconnect()
        cleanUp()
        _connectionState.value = ConnectionState.Disconnected
    }

    private fun cleanUp() {
        gatt?.close()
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

    private fun writeToGeneral(payload: ByteArray) {
        writeChunked(generalWriteChar, payload)
    }

    private fun writeToData(payload: ByteArray) {
        writeChunked(dataWriteChar, payload)
    }

    private fun writeChunked(char: BluetoothGattCharacteristic?, payload: ByteArray) {
        if (char == null || gatt == null) {
            Log.w(TAG, "Cannot write — characteristic or GATT is null")
            return
        }

        if (payload.size <= MAX_WRITE_SIZE) {
            enqueue(GattOp.Write(char, payload))
        } else {
            var offset = 0
            while (offset < payload.size) {
                val end = minOf(offset + MAX_WRITE_SIZE, payload.size)
                enqueue(GattOp.Write(char, payload.copyOfRange(offset, end)))
                offset = end
            }
        }
    }

    sealed class ConnectionState {
        object Disconnected : ConnectionState()
        object Scanning : ConnectionState()
        object Connecting : ConnectionState()
        object Connected : ConnectionState()
        /** Connected, but the known 000055ff service was not found. */
        object ConnectedUnknownProtocol : ConnectionState()
        data class Reconnecting(val attempt: Int) : ConnectionState()
        data class Error(val message: String) : ConnectionState()
    }

    sealed class SensorData {
        data class HeartRate(val bpm: Int) : SensorData()
        data class Battery(val percent: Int) : SensorData()
        data class Firmware(val version: String) : SensorData()
        data class StepCount(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val steps: Int) : SensorData()
        data class StepHistory(val year: Int, val month: Int, val day: Int, val hour: Int, val totalSteps: Int, val runSteps: Int, val walkSteps: Int) : SensorData()
        data class HourlyHeartRate(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val maxHr: Int, val minHr: Int, val avgHr: Int) : SensorData()
    }
}
