package com.solarsync.app.repository

import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.data.dao.*
import com.solarsync.app.data.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SensorRepository @Inject constructor(
    private val heartRateDao: HeartRateDao,
    private val stepDao: StepDao,
    private val batteryDao: BatteryDao,
    private val dailySummaryDao: DailySummaryDao,
    private val connectionManager: HaylouConnectionManager,
    private val scope: CoroutineScope
) {
    val connectionState = connectionManager.connectionState
    val batteryLevel = connectionManager.batteryLevel
    val discoveredDevices = connectionManager.discoveredDevices
    val savedDevice = connectionManager.savedDevice

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        // Listen for incoming sensor data and persist it
        scope.launch {
            connectionManager.sensorData.collect { data ->
                when (data) {
                    is HaylouConnectionManager.SensorData.HeartRate -> {
                        heartRateDao.insert(HeartRateEntity(
                            timestamp = System.currentTimeMillis(),
                            bpm = data.bpm,
                            source = 0
                        ))
                        updateDailySummary()
                    }
                    is HaylouConnectionManager.SensorData.Battery -> {
                        batteryDao.insert(BatteryEntity(
                            timestamp = System.currentTimeMillis(),
                            percent = data.percent
                        ))
                    }
                    is HaylouConnectionManager.SensorData.StepCount -> {
                        val ts = dataTimestamp(data.year, data.month, data.day, data.hour, data.minute)
                        stepDao.insert(StepEntity(
                            timestamp = ts,
                            steps = data.steps,
                            runSteps = 0,
                            walkSteps = 0,
                            year = data.year,
                            month = data.month,
                            day = data.day,
                            hour = data.hour,
                            minute = data.minute
                        ))
                        updateDailySummary()
                    }
                    is HaylouConnectionManager.SensorData.StepHistory -> {
                        val ts = dataTimestamp(data.year, data.month, data.day, data.hour, 0)
                        stepDao.insert(StepEntity(
                            timestamp = ts,
                            steps = data.totalSteps,
                            runSteps = data.runSteps,
                            walkSteps = data.walkSteps,
                            year = data.year,
                            month = data.month,
                            day = data.day,
                            hour = data.hour,
                            minute = 0
                        ))
                        updateDailySummary()
                    }
                    is HaylouConnectionManager.SensorData.HourlyHeartRate -> {
                        val ts = dataTimestamp(data.year, data.month, data.day, data.hour, data.minute)
                        // Store max, min, avg as separate entries for analysis
                        if (data.maxHr > 0) {
                            heartRateDao.insert(HeartRateEntity(ts, data.maxHr, 1))
                        }
                        if (data.minHr > 0 && data.minHr != data.maxHr) {
                            heartRateDao.insert(HeartRateEntity(ts, data.minHr, 1))
                        }
                        if (data.avgHr > 0 && data.avgHr != data.maxHr && data.avgHr != data.minHr) {
                            heartRateDao.insert(HeartRateEntity(ts, data.avgHr, 1))
                        }
                        updateDailySummary()
                    }
                    is HaylouConnectionManager.SensorData.Firmware -> {
                        // Could store in preferences
                    }
                }
            }
        }
    }

    private suspend fun updateDailySummary() {
        val cal = Calendar.getInstance()
        val today = cal.timeInMillis
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfDay = today

        val totalSteps = stepDao.getTotalSteps(startOfDay, endOfDay) ?: 0
        val avgHr = heartRateDao.getAverage(startOfDay, endOfDay) ?: 0f
        val maxHr = heartRateDao.getMax(startOfDay, endOfDay) ?: 0
        val minHr = heartRateDao.getMin(startOfDay, endOfDay) ?: 0

        val dateStr = String.format("%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )

        dailySummaryDao.upsert(DailySummaryEntity(
            date = dateStr,
            totalSteps = totalSteps,
            avgHeartRate = avgHr,
            maxHeartRate = maxHr,
            minHeartRate = minHr,
            activeMinutes = totalSteps / 100, // rough estimate
            lastUpdated = System.currentTimeMillis()
        ))
    }

    private fun dataTimestamp(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun startScan() = connectionManager.startScan()
    fun stopScan() = connectionManager.stopScan()
    fun connectSaved() = connectionManager.connectSaved()
    fun connectToDevice(address: String, name: String?) = connectionManager.connectToDevice(address, name)
    fun forgetDevice() = connectionManager.forgetDevice()
    fun disconnect() = connectionManager.disconnect()
    fun syncTime() = connectionManager.syncTime()

    fun syncAllData() {
        scope.launch {
            _isSyncing.value = true
            connectionManager.syncTime()
            connectionManager.requestBattery()
            connectionManager.requestStepHistory()
            connectionManager.requestHrHistory()
            kotlinx.coroutines.delay(1000)
            _isSyncing.value = false
        }
    }

    fun syncSteps() {
        scope.launch {
            _isSyncing.value = true
            connectionManager.requestStepHistory()
            kotlinx.coroutines.delay(500)
            _isSyncing.value = false
        }
    }

    fun syncHeartRate() {
        scope.launch {
            _isSyncing.value = true
            connectionManager.requestHrHistory()
            kotlinx.coroutines.delay(500)
            _isSyncing.value = false
        }
    }

    // Queries for UI
    fun getRecentHeartRates(limit: Int = 100): Flow<List<HeartRateEntity>> =
        heartRateDao.getRecent(limit)

    fun getHeartRateRange(startTs: Long, endTs: Long): Flow<List<HeartRateEntity>> =
        heartRateDao.getInRange(startTs, endTs)

    fun getStepRange(startTs: Long, endTs: Long): Flow<List<StepEntity>> =
        stepDao.getInRange(startTs, endTs)

    fun getBatteryHistory(startTs: Long, endTs: Long): Flow<List<BatteryEntity>> =
        batteryDao.getInRange(startTs, endTs)

    fun getLatestBattery(): Flow<BatteryEntity?> = batteryDao.getLatest()

    fun getDailySummaries(limit: Int = 30): Flow<List<DailySummaryEntity>> =
        dailySummaryDao.getRecent(limit)

    suspend fun getTodayStats(): TodayStats {
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()

        return TodayStats(
            totalSteps = stepDao.getTotalSteps(startOfDay, now) ?: 0,
            avgHeartRate = heartRateDao.getAverage(startOfDay, now) ?: 0f,
            maxHeartRate = heartRateDao.getMax(startOfDay, now) ?: 0,
            minHeartRate = heartRateDao.getMin(startOfDay, now) ?: 0,
            runSteps = stepDao.getTotalRunSteps(startOfDay, now) ?: 0,
            walkSteps = stepDao.getTotalWalkSteps(startOfDay, now) ?: 0
        )
    }

    suspend fun getAllTimeStats(): AllTimeStats {
        return AllTimeStats(
            totalSteps = dailySummaryDao.getAllTimeSteps() ?: 0,
            daysTracked = 30 // TODO: implement properly
        )
    }

    data class TodayStats(
        val totalSteps: Int,
        val avgHeartRate: Float,
        val maxHeartRate: Int,
        val minHeartRate: Int,
        val runSteps: Int,
        val walkSteps: Int
    )

    data class AllTimeStats(
        val totalSteps: Int,
        val daysTracked: Int
    )
}
