package com.solarsync.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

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

        const val DEVICE_NAME = "Haylou Smart Watch 2"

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
    private val scanner = bluetoothAdapter?.bluetoothLeScanner

    private var gatt: BluetoothGatt? = null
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

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var isScanning = false
    private var activeScanCallback: ScanCallback? = null

    fun startScan() {
        if (isScanning) return
        val bleScanner = scanner
        if (bleScanner == null) {
            _connectionState.value = ConnectionState.Error("Bluetooth LE scanning is unavailable")
            return
        }
        isScanning = true
        _connectionState.value = ConnectionState.Scanning

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.device.name ?: result.scanRecord?.deviceName ?: return
                if (name == DEVICE_NAME && isScanning) {
                    bleScanner.stopScan(this)
                    activeScanCallback = null
                    isScanning = false
                    connect(result.device)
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
                _connectionState.value = ConnectionState.Error("Scan timeout — no watch found")
            }
        }
    }

    private fun connect(device: BluetoothDevice) {
        _connectionState.value = ConnectionState.Connecting

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        Log.d(TAG, "Connected, discovering services...")
                        gatt.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        _connectionState.value = ConnectionState.Disconnected
                        cleanUp()
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _connectionState.value = ConnectionState.Error("Service discovery failed: $status")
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

                if (generalWriteChar == null || generalNotifyChar == null) {
                    _connectionState.value = ConnectionState.Error("Required characteristics not found")
                    return
                }

                enableNotifications(gatt)
            }

            private fun enableNotifications(gatt: BluetoothGatt) {
                generalNotifyChar?.let { enableNotifyOnChar(gatt, it) }
                dataNotifyChar?.let { enableNotifyOnChar(gatt, it) }

                scope.launch {
                    delay(500)
                    _connectionState.value = ConnectionState.Connected
                    // Auto-sync after connection
                    syncTime()
                    requestBattery()
                    requestFirmware()
                }
            }

            private fun enableNotifyOnChar(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                gatt.setCharacteristicNotification(characteristic, true)
                val descriptor = characteristic.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                descriptor?.let {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(it, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        it.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(it)
                    }
                }
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.w(TAG, "Write failed for ${characteristic.uuid}: $status")
                }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                val data = characteristic.value ?: return
                handleIncomingData(characteristic.uuid, data)
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                handleIncomingData(characteristic.uuid, value)
            }
        }

        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, callback)
        }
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
        activeScanCallback?.let { callback -> scanner?.stopScan(callback) }
        activeScanCallback = null
        isScanning = false
        gatt?.disconnect()
        cleanUp()
    }

    private fun cleanUp() {
        gatt?.close()
        gatt = null
        generalWriteChar = null
        generalNotifyChar = null
        dataWriteChar = null
        dataNotifyChar = null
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
            writeToChar(char, payload)
        } else {
            var offset = 0
            while (offset < payload.size) {
                val end = minOf(offset + MAX_WRITE_SIZE, payload.size)
                writeToChar(char, payload.copyOfRange(offset, end))
                offset = end
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun writeToChar(char: BluetoothGattCharacteristic, data: ByteArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt?.writeCharacteristic(char, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            @Suppress("DEPRECATION")
            char.value = data
            @Suppress("DEPRECATION")
            char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            gatt?.writeCharacteristic(char)
        }
    }

    sealed class ConnectionState {
        object Disconnected : ConnectionState()
        object Scanning : ConnectionState()
        object Connecting : ConnectionState()
        object Connected : ConnectionState()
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
