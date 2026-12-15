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
import kotlinx.coroutines.channels.Channel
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

        val SERVICE_FACE: UUID = UUID.fromString("000061ff-0000-1000-8000-00805f9b34fb")
        val CHAR_FACE_WRITE: UUID = UUID.fromString("00006101-0000-1000-8000-00805f9b34fb")
        val CHAR_FACE_NOTIFY: UUID = UUID.fromString("00006102-0000-1000-8000-00805f9b34fb")

        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val PREFS_NAME = "solarsync_prefs"
        private const val PREF_ADDRESS = "saved_device_address"
        private const val PREF_NAME = "saved_device_name"
        /** LS05-1 bind userId. Generated ONCE and never changed: binding with a different
         *  userId can factory-reset the watch. */
        private const val PREF_LS05_USER_ID = "ls05_user_id"

        private const val OP_TIMEOUT_MS = 5_000L
        private const val PERMISSION_MESSAGE = "Bluetooth permission is required — allow Nearby devices in app settings"

        // Command ids used for outgoing requests
        const val CMD_PAIRING: Int = 0x20
        const val CMD_BATTERY: Int = 0xA2
        const val CMD_FIRMWARE: Int = 0xA1
        const val CMD_SET_TIME: Int = 0x04
        const val CMD_GET_STEP_HISTORY: Int = 0xB2
        const val CMD_HR_HISTORY: Int = 0x18

        /** Days of LS05-1 step history fetched on connect and on pull to refresh. */
        const val STEP_HISTORY_DAYS = 7
        /** A day's step history is over once no frame has come for this long. */
        private const val STEP_HISTORY_IDLE_MS = 3_000L
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    private val scanner get() = bluetoothAdapter?.bluetoothLeScanner

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var generalWriteChar: BluetoothGattCharacteristic? = null
    @Volatile private var generalNotifyChar: BluetoothGattCharacteristic? = null
    @Volatile private var dataWriteChar: BluetoothGattCharacteristic? = null
    @Volatile private var dataNotifyChar: BluetoothGattCharacteristic? = null
    @Volatile private var faceWriteChar: BluetoothGattCharacteristic? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    // GATT callbacks arrive on Binder threads, so packet parsing and these emissions never touch the main
    // thread. Collectors (repository, service) hop to their own dispatchers.
    private val _sensorData = MutableSharedFlow<SensorData>(extraBufferCapacity = 512)
    val sensorData: SharedFlow<SensorData> = _sensorData.asSharedFlow()

    /** Every received packet (all characteristics), for the raw_packets table. */
    private val _rawPackets = MutableSharedFlow<RawPacket>(extraBufferCapacity = 512)
    val rawPackets: SharedFlow<RawPacket> = _rawPackets.asSharedFlow()

    // A burst (a week of minute steps) can outrun the collectors' 512-item buffers, and tryEmit dropped
    // whatever didn't fit. Binder threads now hand events to unbounded channels, and one coroutine
    // forwards them in order with emit, which waits for room instead of dropping.
    private val incomingSensorData = Channel<SensorData>(Channel.UNLIMITED)
    private val incomingRawPackets = Channel<RawPacket>(Channel.UNLIMITED)

    private val _silentMode = MutableStateFlow<Boolean?>(null)
    /** True when the watch's silent mode is on; null until the watch reports it. */
    val silentMode: StateFlow<Boolean?> = _silentMode.asStateFlow()

    private val _firmwareVersion = MutableStateFlow<String?>(null)
    val firmwareVersion: StateFlow<String?> = _firmwareVersion.asStateFlow()

    private val _batteryLevel = MutableStateFlow<Int?>(null)
    val batteryLevel: StateFlow<Int?> = _batteryLevel.asStateFlow()

    // ---- Watch model (LS05-1 vs LS02) — every command below branches on this. ----
    private val _watchModel = MutableStateFlow(WatchModel.UNKNOWN)
    /** LS05_1 ("Haylou Solar") or LS02 ("Haylou Smart Watch 2"); UNKNOWN until identified. */
    val watchModel: StateFlow<WatchModel> = _watchModel.asStateFlow()

    /** Name seen when the current connection was started (advertised / saved name). */
    @Volatile private var connectingDeviceName: String? = null

    private val _bindState = MutableStateFlow<BindCode?>(null)
    /** Last LS05-1 bind reply code; null until the watch answers the bind. */
    val bindState: StateFlow<BindCode?> = _bindState.asStateFlow()

    private val _watchFaceInfo = MutableStateFlow<SensorData.WatchFaceInfo?>(null)
    /** LS05-1 watch-face query reply (0x1A); null until queried. */
    val watchFaceInfo: StateFlow<SensorData.WatchFaceInfo?> = _watchFaceInfo.asStateFlow()

    /** Negotiated ATT MTU (default 23 until onMtuChanged reports otherwise). LS05-1 writes
     *  are sized from this; never assume the requested 517. */
    private val _mtu = MutableStateFlow(Ls05Protocol.DEFAULT_MTU)
    val mtu: StateFlow<Int> = _mtu.asStateFlow()
    private var negotiatedMtu: Int
        get() = _mtu.value
        set(value) { _mtu.value = value }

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

    init {
        scope.launch { for (packet in incomingRawPackets) _rawPackets.emit(packet) }
        scope.launch { for (event in incomingSensorData) _sensorData.emit(event) }
        // A confirmation only means something for the current connection.
        scope.launch { _connectionState.collect { if (it !is ConnectionState.Connected) acks.reset() } }
    }

    private val acks = SettingAcks(scope)
    /** Whether the LS05-1 echoed each setting the app sent on this connection. */
    val settingAcks: StateFlow<Map<WatchSetting, AckState>> = acks.state

    @Volatile private var stepHistoryJob: Job? = null
    @Volatile private var stepHistoryJobDays = 0
    /** One event per LS05-1 step-history frame; true for the `0a fd` end marker. */
    private val stepHistoryEvents = Channel<Boolean>(Channel.CONFLATED)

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
        class Read(val characteristic: BluetoothGattCharacteristic) : GattOp()
        class RequestMtu(val mtu: Int) : GattOp()
    }

    private val ops = GattOpQueue<GattOp>()
    @Volatile private var pendingRead: CompletableDeferred<ByteArray?>? = null
    @Volatile private var pendingMtu: CompletableDeferred<Unit>? = null

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onBluetoothOff()
                BluetoothAdapter.STATE_ON -> onBluetoothOn()
            }
        }
    }

    /** The phone's clock or time zone changed (travel, a manual change): set the watch's time again. */
    private val timeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (_connectionState.value is ConnectionState.Connected) syncTime()
        }
    }

    init {
        if (bluetoothAdapter?.isEnabled == false) _connectionState.value = ConnectionState.BluetoothOff
        // The singleton lives as long as the process, so these receivers are never unregistered.
        ContextCompat.registerReceiver(
            context, bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            context, timeChangeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
            },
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
        // Identify the watch BEFORE sending anything model-specific. Advertised name wins;
        // the firmware reply (0x02 on LS05-1 / 0xA1 on LS02) confirms or corrects it later.
        connectingDeviceName = try {
            device.name ?: _savedDevice.value?.name
        } catch (e: SecurityException) {
            _savedDevice.value?.name
        }
        _watchModel.value = identifyWatchModel(connectingDeviceName, _firmwareVersion.value)
        _bindState.value = null
        debugLog.info("Watch model: ${_watchModel.value} (name=$connectingDeviceName)")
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
                faceWriteChar = gatt.getService(SERVICE_FACE)?.getCharacteristic(CHAR_FACE_WRITE)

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

                // MTU: ask for 517, but size every write from what onMtuChanged reports.
                // LS05-1 frames are <= 20 B anyway, so the 23 default already suffices.
                // Queued like any other GATT operation: Android allows only one outstanding at a time.
                enqueue(GattOp.RequestMtu(517))

                if (_watchModel.value == WatchModel.UNKNOWN) {
                    // Second chance: the GATT device name may be known now.
                    val gattName = try { gatt.device.name } catch (e: SecurityException) { null }
                    _watchModel.value = identifyWatchModel(gattName ?: connectingDeviceName, _firmwareVersion.value)
                    debugLog.info("Watch model (re-identified): ${_watchModel.value} (name=$gattName)")
                }

                if (generalWriteChar == null || generalNotifyChar == null) {
                    debugLog.info("Known service 55ff not found - connected, unknown protocol")
                    _connectionState.value = ConnectionState.ConnectedUnknownProtocol
                    return
                }

                _connectionState.value = ConnectionState.Connected
                when (_watchModel.value) {
                    WatchModel.LS05_1 -> {
                        if (dataWriteChar == null || dataNotifyChar == null) {
                            debugLog.info("LS05-1 command channel 60ff/6001/6002 not found - connected, unknown protocol")
                            _connectionState.value = ConnectionState.ConnectedUnknownProtocol
                            return
                        }
                        // LS05-1: bind FIRST (0x20 0x02 + stable userId) on 6001. The post-bind
                        // sync (version/battery/time/live steps) runs when the bind reply
                        // arrives (codes 1 already-bound / 2 confirmed). The GATT queue runs
                        // the bind after the CCCD writes enqueued above.
                        bind()
                    }
                    WatchModel.LS02 -> {
                        // LS02: legacy auto-sync on 33f1 (pairing is a separate user action).
                        syncTime()
                        requestBattery()
                        requestFirmware()
                    }
                    WatchModel.UNKNOWN -> {
                        // Do NOT guess a protocol: no model-specific command is sent until
                        // the watch is identified by name or firmware. Raw packets are still
                        // logged, and Debug "Send raw" stays available.
                        debugLog.info("Watch model unknown - no auto-sync; identify it by name/firmware first")
                    }
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (generation != connectGeneration.get()) return
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    negotiatedMtu = mtu
                    debugLog.info("MTU negotiated: $mtu (payload ${Ls05Protocol.maxPayloadBytes(mtu)} B)")
                }
                pendingMtu?.complete(Unit)
                onOperationComplete { it is GattOp.RequestMtu }
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.w(TAG, "Write failed for ${characteristic.uuid}: $status")
                    debugLog.info("Write failed for ${shortUuid(characteristic.uuid)}: status=$status")
                }
                onOperationComplete { it is GattOp.Write && it.characteristic.uuid == characteristic.uuid }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                @Suppress("DEPRECATION")
                val data = if (status == BluetoothGatt.GATT_SUCCESS) characteristic.value else null
                completeRead(characteristic, data)
            }

            override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
                completeRead(characteristic, if (status == BluetoothGatt.GATT_SUCCESS) value else null)
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    debugLog.info("Descriptor write failed for ${shortUuid(descriptor.characteristic.uuid)}: status=$status")
                }
                onOperationComplete { it is GattOp.EnableNotify && it.characteristic.uuid == descriptor.characteristic.uuid }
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

        val delayMs = reconnectDelayMs(attempt)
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
        ops.add(op)
        drainQueue()
    }

    private fun drainQueue() {
        while (true) {
            val next = ops.takeNext() ?: return

            val started = try {
                execute(next.op)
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
                    if (ops.timeOut(next.token)) {
                        debugLog.info("GATT operation timed out")
                        pendingRead?.complete(null)
                        pendingMtu?.complete(Unit)
                        drainQueue()
                    }
                }
                return
            }
            ops.notStarted(next)
            if (next.op is GattOp.RequestMtu) pendingMtu?.complete(Unit)
        }
    }

    private fun completeRead(characteristic: BluetoothGattCharacteristic, data: ByteArray?) {
        if (ops.complete { it is GattOp.Read && it.characteristic.uuid == characteristic.uuid }) {
            pendingRead?.complete(data)
            drainQueue()
        } else {
            debugLog.info("Ignored a late read of ${shortUuid(characteristic.uuid)}")
        }
    }

    /**
     * A completion callback. It frees the queue only when it belongs to the operation in flight ([matches]):
     * a late callback for an operation the watchdog already gave up on must not start a second one.
     */
    private fun onOperationComplete(matches: (GattOp) -> Boolean) {
        if (ops.complete(matches)) drainQueue()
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
                    val hex = if (op.action == BleDebugLog.ACTION_NOTIFICATION) redactedNotificationHex(op.data) else op.data.toSpacedHex()
                    debugLog.info("TX failed to start on ${shortUuid(c.uuid)}: $hex")
                }
                ok
            }
            is GattOp.Read -> g.readCharacteristic(op.characteristic)
            is GattOp.RequestMtu -> g.requestMtu(op.mtu)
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

    /**
     * Send raw bytes to any discovered writable characteristic (Debug screen). Returns null once queued,
     * or why nothing was sent. Commands that can reset or switch off the watch are refused.
     */
    fun sendRaw(info: GattCharInfo, data: ByteArray): String? {
        val boundUserId = prefs.getInt(PREF_LS05_USER_ID, 0).takeIf { it != 0 }
        // The bytes go out in chunks and each chunk is a frame of its own, so every chunk is checked.
        for (start in data.indices step LsProtocol.MAX_WRITE_SIZE) {
            val frame = data.copyOfRange(start, minOf(start + LsProtocol.MAX_WRITE_SIZE, data.size))
            val refusal = Ls05Protocol.rawSendRefusal(frame, boundUserId)
            if (refusal != null) {
                debugLog.info("Send raw refused: $refusal")
                return refusal
            }
        }
        val c = gatt?.getService(info.serviceUuid)?.getCharacteristic(info.uuid) ?: return "Not connected"
        writeChunked(c, data, "manual send", LsProtocol.MAX_WRITE_SIZE)
        return null
    }

    private fun handleIncomingData(charUuid: UUID, data: ByteArray) {
        if (data.isEmpty()) return
        if (uploadJob?.isActive == true && (charUuid == CHAR_DATA_NOTIFY || charUuid == CHAR_FACE_NOTIFY)) {
            _uploadFrames.value = (_uploadFrames.value + "${shortUuid(charUuid)}: ${data.toSpacedHex()}").takeLast(5)
            val wait = uploadReplyWait
            if (wait != null && charUuid == CHAR_DATA_NOTIFY && wait.first(data)) wait.second.complete(data)
        }

        if (_watchModel.value == WatchModel.LS05_1 && charUuid == CHAR_DATA_NOTIFY && (data[0].toInt() and 0xFF) == Ls05Protocol.CMD_STEP_HISTORY) {
            stepHistoryEvents.trySend(data.size >= 2 && (data[1].toInt() and 0xFF) == 0xFD)
        }
        if (_watchModel.value == WatchModel.LS05_1 && charUuid == CHAR_DATA_NOTIFY) acks.onFrame(data)

        // Route by watch model AND characteristic. LS05-1 speaks on 6001/6002, plus sleep frames on 6102;
        // 33f2 on an LS05-1 is a config blob, never a command reply. LS02 speaks on
        // 33f1/33f2 (general) and 6001/6002 (data). UNKNOWN: log raw only, parse nothing.
        val parsed: List<SensorData>? = when (_watchModel.value) {
            WatchModel.LS05_1 -> when (charUuid) {
                CHAR_DATA_NOTIFY -> Ls05Protocol.parse6002(data)
                CHAR_FACE_NOTIFY -> if (uploadJob?.isActive == true) null else Ls05Protocol.parse6102(data)
                else -> null
            }
            WatchModel.LS02 -> when (charUuid) {
                CHAR_GENERAL_NOTIFY -> LsProtocol.parseGeneral(data)
                CHAR_DATA_NOTIFY -> LsProtocol.parseData(data)
                else -> null
            }
            WatchModel.UNKNOWN -> null
        }
        incomingRawPackets.trySend(RawPacket(System.currentTimeMillis(), shortUuid(charUuid), data.toSpacedHex(), parsed != null))
        parsed?.forEach { event ->
            when (event) {
                is SensorData.Battery -> _batteryLevel.value = event.percent
                is SensorData.SilentMode -> _silentMode.value = event.enabled
                is SensorData.Firmware -> {
                    _firmwareVersion.value = event.version
                    // Firmware confirms/corrects the model (RH192… = LS05-1, RH208… = LS02).
                    val identified = identifyWatchModel(connectingDeviceName, event.version)
                    if (identified != WatchModel.UNKNOWN && identified != _watchModel.value) {
                        _watchModel.value = identified
                        debugLog.info("Watch model corrected by firmware ${event.version}: $identified")
                    }
                }
                is SensorData.WatchFaceInfo -> _watchFaceInfo.value = event
                is SensorData.BindReply -> onBindReply(event.code)
                else -> Unit
            }
            incomingSensorData.trySend(event)
        }
    }

    /** LS05-1 bind reply: codes 1 (already bound) and 2 (confirmed) unlock the post-bind sync. */
    private fun onBindReply(code: BindCode) {
        _bindState.value = code
        debugLog.info("LS05-1 bind reply: $code")
        when (code) {
            BindCode.ALREADY_BOUND, BindCode.CONFIRMED -> postBindSync()
            BindCode.PROMPT_SHOWN -> debugLog.info("Bind prompt shown on watch (~35 s) - waiting for confirmation")
            BindCode.WAIT -> Unit // watch is still deciding; a later reply follows
            BindCode.CANCELLED -> debugLog.info("Bind cancelled on watch - call bind() to retry")
            BindCode.UNKNOWN -> debugLog.info("Unknown bind reply code")
        }
    }

    /** Runs after a successful LS05-1 bind: version, battery, time, live steps, step and sleep history. */
    private fun postBindSync() {
        requestFirmware()
        requestBattery()
        syncTime()
        requestLiveSteps()
        requestStepHistory(STEP_HISTORY_DAYS)
        requestSleepHistory()
    }

    // ---- Public command API ----

    // ---- Public command API ----
    // Every command branches on the watch model. LS05-1 writes go to 6001 (write-without-
    // response); LS02 writes go to 33f1. Sending an LS02 ID to an LS05-1 (or vice versa)
    // is a protocol error, so unknown-model calls are refused, not guessed.

    /** Stable LS05-1 bind userId: generated once, stored, never changed (a different
     *  userId can factory-reset the watch). */
    fun ls05UserId(): Int {
        val stored = prefs.getInt(PREF_LS05_USER_ID, 0)
        if (stored != 0) return stored
        val fresh = kotlin.random.Random.nextInt(1, Int.MAX_VALUE)
        // commit(), not apply(): if the app dies before an async write lands, the next launch would bind
        // with a new id, which can factory-reset the watch.
        prefs.edit().putInt(PREF_LS05_USER_ID, fresh).commit()
        return fresh
    }

    /** LS05-1 bind: `20 02 <userId u32 BE>` on 6001. Required first on every connection;
     *  the watch shows a prompt (~35 s) the first time. Safe to retry after CANCELLED. */
    fun bind() {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("bind() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(Ls05Protocol.buildBind(ls05UserId()), "bind", Ls05Protocol.maxPayloadBytes(negotiatedMtu))
    }

    fun syncTime() {
        val cal = java.util.Calendar.getInstance()
        val year = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH) + 1
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val min = cal.get(java.util.Calendar.MINUTE)
        val sec = cal.get(java.util.Calendar.SECOND)
        val utcOffsetHours = Ls05Protocol.utcOffsetHours(
            java.time.ZoneId.systemDefault().rules.getOffset(java.time.Instant.now()).totalSeconds
        )

        when (_watchModel.value) {
            WatchModel.LS05_1 -> writeToData(
                Ls05Protocol.buildTime(year, month, day, hour, min, sec, utcOffsetHours), "time sync",
                Ls05Protocol.maxPayloadBytes(negotiatedMtu)
            )
            WatchModel.LS02 -> {
                // LS02 time frame: 8 bytes, no trailing 0x00.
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
            WatchModel.UNKNOWN -> debugLog.info("syncTime() refused - watch model unknown")
        }
    }

    fun requestBattery() {
        when (_watchModel.value) {
            // LS05-1 battery is 0x03 on 6001 (NOT LS02 0xA2 on 33f1).
            WatchModel.LS05_1 -> writeToData(
                Ls05Protocol.buildBatteryRequest(), "battery",
                Ls05Protocol.maxPayloadBytes(negotiatedMtu)
            )
            WatchModel.LS02 -> writeToGeneral(byteArrayOf(CMD_BATTERY.toByte()), "battery")
            WatchModel.UNKNOWN -> debugLog.info("requestBattery() refused - watch model unknown")
        }
    }

    fun requestFirmware() {
        when (_watchModel.value) {
            // LS05-1 version is 0x02 on 6001 (NOT LS02 0xA1 on 33f1).
            WatchModel.LS05_1 -> writeToData(
                Ls05Protocol.buildVersionRequest(), "firmware",
                Ls05Protocol.maxPayloadBytes(negotiatedMtu)
            )
            WatchModel.LS02 -> writeToGeneral(byteArrayOf(CMD_FIRMWARE.toByte()), "firmware")
            WatchModel.UNKNOWN -> debugLog.info("requestFirmware() refused - watch model unknown")
        }
    }

    /** LS05-1 live steps (0x09 on 6001): today's cumulative walk + run total. */
    fun requestLiveSteps() {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("requestLiveSteps() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildLiveStepsRequest(), "live steps",
            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    /** LS05-1 live heart rate (0x16 on 6001): ~1/s stream while the watch measures. */
    fun requestLiveHeartRate() {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("requestLiveHeartRate() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildLiveHeartRateRequest(), "live heart rate",
            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    /** LS05-1 sleep history (`1d 01`): the watch answers with the last night's header, records and `1d 02`. */
    fun requestSleepHistory() {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("requestSleepHistory() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildSleepHistoryRequest(), "sleep history",
            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    /**
     * Step history. LS05-1: `0a YY YY MM DD 00 00` for each of the last [days] days, newest first,
     * one at a time: the next day is asked for after `0a fd` or once the frames stop coming.
     * LS02 has a single request and ignores [days].
     */
    fun requestStepHistory(days: Int = 1) {
        when (_watchModel.value) {
            WatchModel.LS05_1 -> {
                val wanted = days.coerceAtLeast(1)
                if (stepHistoryJob?.isActive == true && wanted <= stepHistoryJobDays) return
                stepHistoryJob?.cancel()
                stepHistoryJobDays = wanted
                stepHistoryJob = scope.launch {
                    val today = java.time.LocalDate.now()
                    for (back in 0 until wanted) {
                        while (stepHistoryEvents.tryReceive().isSuccess) Unit
                        writeToData(
                            Ls05Protocol.buildStepHistoryRequest(today.minusDays(back.toLong())), "step history",
                            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
                        )
                        while (true) {
                            val ended = withTimeoutOrNull(STEP_HISTORY_IDLE_MS) { stepHistoryEvents.receive() } ?: break
                            if (ended) break
                        }
                    }
                }
            }
            WatchModel.LS02 -> {
                val payload = byteArrayOf(CMD_GET_STEP_HISTORY.toByte(), 0x03, 0x01)
                writeToGeneral(payload, "step history")
            }
            WatchModel.UNKNOWN -> debugLog.info("requestStepHistory() refused - watch model unknown")
        }
    }

    /**
     * LS02-only HR history pull (`18 FA` on 6001/6002 Data2). On LS05-1 there is NO
     * published history-pull command — HR summary/per-minute frames are pushed during
     * a live measurement instead (see [requestLiveHeartRate]). Refused on LS05-1.
     */
    fun requestHrHistory() {
        if (_watchModel.value != WatchModel.LS02) {
            debugLog.info("requestHrHistory() refused - no LS05-1 history-pull command exists")
            return
        }
        val payload = byteArrayOf(CMD_HR_HISTORY.toByte(), 0xFA.toByte())
        writeToData(payload, "heart-rate history")
    }

    /** Auto heart-rate monitoring (`18 01`/`18 02`): on 6001 for both models. */
    fun setHeartRateMonitoring(enabled: Boolean) {
        when (_watchModel.value) {
            WatchModel.LS05_1 -> acks.send(WatchSetting.HEART_RATE) {
                writeToData(Ls05Protocol.buildHeartRateAuto(enabled), "heart-rate monitoring", Ls05Protocol.maxPayloadBytes(negotiatedMtu))
            }
            WatchModel.LS02 -> writeToData(LsProtocol.buildHeartRateMonitoring(enabled), "heart-rate monitoring")
            WatchModel.UNKNOWN -> debugLog.info("setHeartRateMonitoring() refused - watch model unknown")
        }
    }

    /** Display format (0x01): units and 12/24 h. Sent to 6001 on LS05-1, to the general characteristic on LS02. */
    fun setDisplayFormat(metric: Boolean, is24h: Boolean) {
        when (_watchModel.value) {
            WatchModel.LS05_1 -> acks.send(WatchSetting.DISPLAY) {
                writeToData(Ls05Protocol.buildDisplayFormat(metric, is24h), "display format", Ls05Protocol.maxPayloadBytes(negotiatedMtu))
            }
            WatchModel.LS02 -> writeToGeneral(LsProtocol.buildDisplayFormat(metric, is24h), "display format")
            WatchModel.UNKNOWN -> debugLog.info("setDisplayFormat() refused - watch model unknown")
        }
    }

    /**
     * User profile (0x05). LS02 takes the short user-info frame; LS05-1 takes the 19-byte profile,
     * which also carries [languageId] and [metric].
     */
    fun setUserInfo(
        heightCm: Int, weightKg: Int, screenTimeoutSec: Int, stepGoal: Int,
        liftWrist: Boolean, age: Int, gender: Gender, languageId: Int = Ls05Language.ENGLISH, metric: Boolean = true,
        hrHigh: Int = 255, hrLow: Int = 0, lostWarning: Boolean = false
    ) {
        when (_watchModel.value) {
            WatchModel.LS05_1 -> {
                val profile = Ls05Protocol.buildUserProfile(
                    heightCm, weightKg, screenTimeoutSec, stepGoal, liftWrist, age,
                    gender == Gender.MALE, languageId, metric, hrHigh, hrLow, lostWarning
                )
                acks.send(WatchSetting.PROFILE) { writeToData(profile, "user profile", Ls05Protocol.maxPayloadBytes(negotiatedMtu)) }
            }
            WatchModel.LS02 -> writeToGeneral(
                LsProtocol.buildUserInfo(heightCm, weightKg, screenTimeoutSec, stepGoal, liftWrist, age, gender), "user info"
            )
            WatchModel.UNKNOWN -> debugLog.info("setUserInfo() refused - watch model unknown")
        }
    }

    /** LS02 weather (current + 3 days, LS02 layout). See [setWeather7Day] for LS05-1. */
    fun setWeather(forecast: WeatherForecast) {
        if (_watchModel.value != WatchModel.LS02) {
            debugLog.info("setWeather() ignored - use setWeather7Day() for LS05-1")
            return
        }
        LsProtocol.buildWeather(forecast).forEach { writeToGeneral(it, "weather") }
    }

    /** LS05-1 weather: 7 days in 3 frames (0x11 on 6001). */
    fun setWeather7Day(forecast: WeatherForecast7Day) {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("setWeather7Day() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        Ls05Protocol.buildWeather7Day(forecast).forEach {
            writeToData(it, "weather", Ls05Protocol.maxPayloadBytes(negotiatedMtu))
        }
    }

    /** LS05-1 alarm: set one of the 3 slots (repeatMask is a weekday bitmask, 0x7f = daily). */
    fun setAlarm(alarm: AlarmSlot) {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("setAlarm() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildAlarmSet(alarm.slot, alarm.repeatMask, alarm.hour, alarm.minute),
            "alarm set", Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    /** LS05-1 alarm: disable one of the 3 slots. */
    fun disableAlarm(slot: Int) {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("disableAlarm() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildAlarmDisable(slot), "alarm disable",
            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    /** LS05-1 find my watch: start or stop the watch's ring/buzz. */
    fun findWatch(start: Boolean) {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("findWatch() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildFindWatch(start), if (start) "find watch" else "find watch stop",
            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    /** LS05-1 sedentary reminder (0x14). */
    fun setSedentaryReminder(
        enabled: Boolean, intervalMin: Int, startHour: Int, startMinute: Int,
        endHour: Int, endMinute: Int, skipLunch: Boolean
    ) {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("setSedentaryReminder() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        val frame = Ls05Protocol.buildSedentaryReminder(enabled, intervalMin, startHour, startMinute, endHour, endMinute, skipLunch)
        acks.send(WatchSetting.SEDENTARY) { writeToData(frame, "sedentary reminder", Ls05Protocol.maxPayloadBytes(negotiatedMtu)) }
    }

    /** LS05-1 watch Do Not Disturb (0x15). */
    fun setWatchDoNotDisturb(enabled: Boolean, startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("setWatchDoNotDisturb() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        val frame = Ls05Protocol.buildDoNotDisturb(enabled, startHour, startMinute, endHour, endMinute)
        acks.send(WatchSetting.DND) { writeToData(frame, "watch do not disturb", Ls05Protocol.maxPayloadBytes(negotiatedMtu)) }
    }

    /** LS05-1 watch-face query (0x1A 0x01). Reply lands in [watchFaceInfo]. */
    fun queryWatchFace() {
        if (_watchModel.value != WatchModel.LS05_1) {
            debugLog.info("queryWatchFace() ignored - watch is not LS05-1 (${_watchModel.value})")
            return
        }
        writeToData(
            Ls05Protocol.buildWatchFaceQuery(), "watch-face query",
            Ls05Protocol.maxPayloadBytes(negotiatedMtu)
        )
    }

    // ---- Watch-face upload (1a 02, 1b-indexed packets on 6101 with 4 KiB block acks, 1a 03 00) ----

    private val _uploadState = MutableStateFlow<WatchFaceUploadState>(WatchFaceUploadState.Idle)
    val uploadState: StateFlow<WatchFaceUploadState> = _uploadState.asStateFlow()

    private val _uploadFrames = MutableStateFlow<List<String>>(emptyList())
    /** The last few frames the watch sent on 6002/6102 during the upload. */
    val uploadFrames: StateFlow<List<String>> = _uploadFrames.asStateFlow()

    private val _chosenFace = MutableStateFlow<FaceFile?>(null)
    /** Name and size of the file held for upload; stays after an upload so it can be sent again. */
    val chosenFace: StateFlow<FaceFile?> = _chosenFace.asStateFlow()

    @Volatile private var pendingFace: ByteArray? = null
    @Volatile private var uploadJob: Job? = null
    /** The 6002 frame the upload is waiting for: (matches, reply). */
    @Volatile private var uploadReplyWait: Pair<(ByteArray) -> Boolean, CompletableDeferred<ByteArray>>? = null

    /**
     * Accepts [rawBytes] for upload if they fit the watch's limit. A .zip is opened and its
     * largest "HSWT" entry is used; other files are sent as they are (flagged if they do not look like a face).
     * Unzipping can take a while, so call it off the main thread.
     */
    fun chooseWatchFaceFile(rawName: String, rawBytes: ByteArray) {
        if (uploadJob?.isActive == true) return
        var name = rawName
        var bytes = rawBytes
        var noFaceInZip = false
        val tooLarge = bytes.size > WatchFaceFiles.MAX_PICK_BYTES
        if (!tooLarge && bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
        ) {
            val entry = extractFaceFromZip(bytes)
            if (entry != null) {
                name = entry.first
                bytes = entry.second
            } else {
                noFaceInZip = true
            }
        }
        val max = _watchFaceInfo.value?.maxSizeBytes
        pendingFace = null
        _chosenFace.value = null
        _uploadFrames.value = emptyList()
        _uploadState.value = when {
            tooLarge -> WatchFaceUploadState.Failed("The file is too large to be a watch face.")
            noFaceInZip -> WatchFaceUploadState.Failed("This .zip has no LS05 face file inside.")
            bytes.isEmpty() -> WatchFaceUploadState.Failed("The file is empty.")
            max != null && bytes.size > max ->
                WatchFaceUploadState.Failed("The file is ${bytes.size} bytes; the watch accepts at most $max.")
            else -> {
                pendingFace = bytes
                _chosenFace.value = FaceFile(name, bytes.size.toLong(), Ls05Protocol.isWatchFaceFile(bytes))
                WatchFaceUploadState.FileChosen(name, bytes.size.toLong())
            }
        }
    }

    private fun extractFaceFromZip(zip: ByteArray): Pair<String, ByteArray>? =
        try {
            WatchFaceFiles.largestFaceInZip(zip)
        } catch (e: java.io.IOException) {
            debugLog.info("Could not read the .zip: ${e.message}")
            null
        }

    fun clearWatchFaceUpload() {
        if (uploadJob?.isActive == true) return
        pendingFace = null
        _chosenFace.value = null
        _uploadState.value = WatchFaceUploadState.Idle
    }

    fun cancelWatchFaceUpload() {
        if (uploadJob?.isActive != true) return
        debugLog.info("Watch-face upload cancelled by the user")
        uploadJob?.cancel()
    }

    fun startWatchFaceUpload() {
        val file = pendingFace ?: return
        if (uploadJob?.isActive == true) return
        uploadJob = scope.launch {
            try {
                _uploadFrames.value = emptyList()
                _uploadState.value = runWatchFaceUpload(file)
            } catch (e: CancellationException) {
                _uploadState.value = WatchFaceUploadState.Failed("Cancelled. No further data was sent.")
                throw e
            } finally {
                uploadReplyWait = null
            }
        }
    }

    private fun uploadConnected() = gatt != null && _connectionState.value == ConnectionState.Connected

    private fun expectUploadReply(matches: (ByteArray) -> Boolean): CompletableDeferred<ByteArray> {
        val reply = CompletableDeferred<ByteArray>()
        uploadReplyWait = matches to reply
        return reply
    }

    private suspend fun awaitUploadReply(reply: CompletableDeferred<ByteArray>, timeoutMs: Long): ByteArray? =
        withTimeoutOrNull(timeoutMs) { reply.await() }.also { uploadReplyWait = null }

    private suspend fun awaitQueueIdle() {
        withTimeoutOrNull(OP_TIMEOUT_MS) {
            while (!ops.isIdle) delay(5)
        }
    }

    private suspend fun readCharacteristic(c: BluetoothGattCharacteristic): ByteArray? {
        awaitQueueIdle()
        val read = CompletableDeferred<ByteArray?>()
        pendingRead = read
        enqueue(GattOp.Read(c))
        return withTimeoutOrNull(OP_TIMEOUT_MS) { read.await() }.also { pendingRead = null }
    }

    private suspend fun requestMtuAndWait(mtu: Int) {
        awaitQueueIdle()
        val changed = CompletableDeferred<Unit>()
        pendingMtu = changed
        try {
            enqueue(GattOp.RequestMtu(mtu))
            withTimeoutOrNull(5_000) { changed.await() }
        } finally {
            pendingMtu = null
        }
    }

    private enum class FaceSendOutcome { DONE, RETRY, DROPPED }

    private suspend fun runWatchFaceUpload(file: ByteArray): WatchFaceUploadState {
        fun fail(reason: String): WatchFaceUploadState {
            debugLog.info("Watch-face upload failed: $reason")
            return WatchFaceUploadState.Failed(reason)
        }
        if (_watchModel.value != WatchModel.LS05_1) return fail("Only the Haylou Solar LS05 is supported.")
        if (!uploadConnected()) return fail("The watch is not connected.")
        val writer = faceWriteChar ?: return fail("The watch has no face upload channel (6101).")
        _uploadState.value = WatchFaceUploadState.Starting

        if (_watchFaceInfo.value == null) {
            queryWatchFace()
            withTimeoutOrNull(5_000) { _watchFaceInfo.filterNotNull().first() }
        }
        val max = _watchFaceInfo.value?.maxSizeBytes ?: return fail("The watch did not report its face size limit.")
        if (file.size > max) return fail("The file is ${file.size} bytes; the watch accepts at most $max.")

        val reported = readCharacteristic(writer)
        val want = if (reported != null && reported.size >= 2) {
            ((reported[0].toInt() and 0xFF) shl 8) or (reported[1].toInt() and 0xFF)
        } else null
        val wanted = want?.takeIf { it > 0 } ?: Ls05Protocol.DEFAULT_FACE_PACKET_SIZE
        if (negotiatedMtu < wanted) requestMtuAndWait(minOf(wanted, 517))
        val payload = Ls05Protocol.watchFacePacketSize(want, negotiatedMtu)
        debugLog.info("Watch-face packet size: watch wants $wanted, link MTU $negotiatedMtu, payload $payload B")
        if (payload < 17) return fail("The Bluetooth packet size is too small ($negotiatedMtu).")

        val packets = Ls05Protocol.splitWatchFace(file, payload)
        debugLog.info("Watch-face upload: ${file.size} bytes, ${packets.size} packets")
        if (packets.size > 0xFFFF) return fail("The file needs more packets than the 2-byte index can count.")

        val pacing = listOf(10 to 30L, 5 to 30L, 2 to 20L)
        var lastReason = "no answer"
        for ((attempt, pace) in pacing.withIndex()) {
            if (attempt > 0) {
                debugLog.info("Watch-face upload interrupted ($lastReason), retrying (${attempt + 1}/${pacing.size})")
                _uploadState.value = WatchFaceUploadState.Starting
                delay(3_000)
            }
            if (!uploadConnected()) return fail("The connection dropped before the transfer started.")
            val ready = expectUploadReply { Ls05Protocol.isWatchFaceReply(it) && it[1] == 0x02.toByte() }
            writeToData(Ls05Protocol.buildWatchFaceUploadStart(), "watch-face upload start", Ls05Protocol.maxPayloadBytes(negotiatedMtu))
            val startReply = awaitUploadReply(ready, 10_000) ?: return fail("The watch did not get ready for the upload.")
            debugLog.info("Watch-face upload start reply: ${startReply.toSpacedHex()}")

            var reason = "no answer"
            val outcome = sendFacePackets(writer, packets, pace.first, pace.second) { reason = it }
            when (outcome) {
                FaceSendOutcome.DONE -> break
                FaceSendOutcome.DROPPED -> return fail("The connection dropped during the transfer.")
                FaceSendOutcome.RETRY -> {
                    lastReason = reason
                    if (attempt == pacing.lastIndex) {
                        return fail("The transfer was interrupted ${pacing.size} times (last: $lastReason). Keep the watch close to the phone and try again.")
                    }
                }
            }
        }
        if (!uploadConnected()) return fail("The connection dropped before the last step.")

        _uploadState.value = WatchFaceUploadState.Finishing
        delay(1_000)
        val result = expectUploadReply {
            Ls05Protocol.isWatchFaceReply(it) && it.size >= 3 && it[1] == 0x03.toByte() && (it[2].toInt() and 0xFF) in 0..2
        }
        writeToData(Ls05Protocol.buildWatchFaceUploadEnd(), "watch-face upload end", Ls05Protocol.maxPayloadBytes(negotiatedMtu))
        val endReply = awaitUploadReply(result, 20_000) ?: return fail("The watch did not report the result.")
        debugLog.info("Watch-face upload result: ${endReply.toSpacedHex()}")
        return when (endReply[2].toInt() and 0xFF) {
            0 -> {
                queryWatchFace()
                WatchFaceUploadState.Done(endReply.toSpacedHex())
            }
            1 -> fail("The watch rejected the file: checksum (file check) failed.")
            else -> fail("The watch rejected the file: it is too big.")
        }
    }

    private suspend fun sendFacePackets(
        writer: BluetoothGattCharacteristic,
        packets: List<ByteArray>,
        every: Int,
        pauseMs: Long,
        onReason: (String) -> Unit
    ): FaceSendOutcome {
        val n = packets.size
        var idx = 0
        var inBlock = 0
        while (idx < n) {
            if (!uploadConnected()) return FaceSendOutcome.DROPPED
            _uploadState.value = WatchFaceUploadState.Sending(idx, n)
            val data = packets[idx]
            val blockEnd = inBlock + data.size >= Ls05Protocol.FACE_BLOCK_BYTES && idx + 1 < n
            val reply = if (blockEnd) expectUploadReply { Ls05Protocol.isWatchFaceReply(it) } else null
            enqueue(GattOp.Write(writer, Ls05Protocol.buildWatchFacePacket(idx, data), "watch-face packet ${idx + 1}/$n"))
            awaitQueueIdle()
            inBlock += data.size
            if (idx % every == every - 1) delay(pauseMs)
            if (reply == null) {
                idx++
                continue
            }
            val ack = awaitUploadReply(reply, 12_000)
            if (ack != null && ack.size >= 3 && ack[1] == 0x03.toByte() && ack[2] == 0x04.toByte()) {
                inBlock = 0
                idx++
            } else if (ack != null && ack.size >= 5 && ack[1] == 0x03.toByte() && ack[2] == 0x03.toByte()) {
                val resend = ((ack[3].toInt() and 0xFF) shl 8) or (ack[4].toInt() and 0xFF)
                if (resend >= n) {
                    onReason(ack.toSpacedHex())
                    return FaceSendOutcome.RETRY
                }
                idx = resend
                inBlock = 0
            } else {
                onReason(ack?.toSpacedHex() ?: "no answer")
                return FaceSendOutcome.RETRY
            }
        }
        return FaceSendOutcome.DONE
    }

    /**
     * Send a notification-style alert to the watch. Returns false if not connected.
     * [type] is an LS05-1 notification type ([Ls05NotificationType]); on LS02 it is
     * translated to the closest LS02 alert type.
     */
    fun sendAlert(type: Int, text: String): Boolean {
        if (gatt == null) return false
        return when (_watchModel.value) {
            WatchModel.LS05_1 -> {
                if (dataWriteChar == null) return false
                Ls05Protocol.buildAlert(type, text).forEach {
                    writeToData(it, BleDebugLog.ACTION_NOTIFICATION, Ls05Protocol.maxPayloadBytes(negotiatedMtu))
                }
                true
            }
            WatchModel.LS02 -> {
                if (generalWriteChar == null) return false
                LsProtocol.buildAlert(Ls05Protocol.toLs02AlertType(type), text)
                    .forEach { writeToGeneral(it, BleDebugLog.ACTION_NOTIFICATION) }
                true
            }
            WatchModel.UNKNOWN -> {
                debugLog.info("sendAlert() refused - watch model unknown")
                false
            }
        }
    }

    /** LS02-only pairing (0x20 pair-key exchange on 33f1). LS05-1 uses [bind] instead. */
    fun pair(key: ByteArray = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())) {
        if (_watchModel.value != WatchModel.LS02) {
            debugLog.info("pair() ignored - LS05-1 uses bind(), not the LS02 pair-key exchange")
            return
        }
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
        stepHistoryJob?.cancel()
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
        faceWriteChar = null
        pendingRead?.complete(null)
        pendingMtu?.complete(Unit)
        ops.clear()
        _writableCharacteristics.value = emptyList()
    }

    private fun writeToGeneral(payload: ByteArray, action: String? = null): Boolean {
        // LS02 writes are capped at 48 B (ls02-re). LS05-1 never uses this path.
        return writeChunked(generalWriteChar, payload, action, LsProtocol.MAX_WRITE_SIZE)
    }

    private fun writeToData(payload: ByteArray, action: String? = null, maxChunk: Int = LsProtocol.MAX_WRITE_SIZE): Boolean {
        return writeChunked(dataWriteChar, payload, action, maxChunk)
    }

    private fun writeChunked(char: BluetoothGattCharacteristic?, payload: ByteArray, action: String? = null, maxChunk: Int = LsProtocol.MAX_WRITE_SIZE): Boolean {
        if (char == null || gatt == null) {
            Log.w(TAG, "Cannot write — characteristic or GATT is null")
            return false
        }

        if (payload.size <= maxChunk) {
            enqueue(GattOp.Write(char, payload, action))
        } else {
            var offset = 0
            while (offset < payload.size) {
                val end = minOf(offset + maxChunk, payload.size)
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
