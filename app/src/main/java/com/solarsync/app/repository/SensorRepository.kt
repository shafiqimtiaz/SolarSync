package com.solarsync.app.repository

import android.content.Context
import android.util.Log
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.SensorData
import com.solarsync.app.ble.WeatherForecast
import com.solarsync.app.ble.hasBluetoothConnectPermission
import com.solarsync.app.data.dao.*
import com.solarsync.app.data.entity.*
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.workoutStats
import com.solarsync.app.service.WatchConnectionService
import com.solarsync.app.weather.WeatherClient
import com.solarsync.app.widget.SolarWidget
import com.solarsync.app.settings.SettingsRepository
import com.solarsync.app.settings.WatchSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(FlowPreview::class)
@Singleton
class SensorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val heartRateDao: HeartRateDao,
    private val stepDao: StepDao,
    private val minuteStepDao: MinuteStepDao,
    private val batteryDao: BatteryDao,
    private val dailySummaryDao: DailySummaryDao,
    private val rawPacketDao: RawPacketDao,
    private val workoutDao: WorkoutDao,
    private val connectionManager: HaylouConnectionManager,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope
) {
    val connectionState = connectionManager.connectionState
    val batteryLevel = connectionManager.batteryLevel
    val discoveredDevices = connectionManager.discoveredDevices
    val savedDevice = connectionManager.savedDevice
    val silentMode = connectionManager.silentMode
    val firmwareVersion = connectionManager.firmwareVersion

    /** Pulses from the watch (find phone, music, hang up). */
    val watchActions: Flow<SensorData.WatchAction> = connectionManager.sensorData.filterIsInstance()

    val unknownPacketCount: Flow<Int> = rawPacketDao.unknownCount()

    /** When watch data last arrived (epoch ms, 0 = never). */
    val lastSyncMs: StateFlow<Long> = settings.lastSyncMs

    private val _weatherStatus = MutableStateFlow<String?>(null)
    /** Result of the last weather update, in words. */
    val weatherStatus: StateFlow<String?> = _weatherStatus.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _todaySteps = MutableStateFlow(0)
    /** Today's step total (see [totalStepsFor]); refreshed after every data change. */
    val todaySteps: StateFlow<Int> = _todaySteps.asStateFlow()

    /** Days whose daily_summary needs recomputing. */
    private val dirtyDays = ConcurrentHashMap.newKeySet<LocalDate>()
    private val summaryTrigger = Channel<Unit>(Channel.CONFLATED)

    private val zone get() = ZoneId.systemDefault()

    init {
        scope.launch {
            rawPacketDao.deleteOlderThan(System.currentTimeMillis() - RAW_PACKET_RETENTION_MS)
            dailySummaryDao.getDataHourBuckets()
                .mapTo(HashSet()) { Instant.ofEpochMilli(it * 3_600_000L).atZone(zone).toLocalDate() }
                .let { dirtyDays.addAll(it) }
            dirtyDays.add(LocalDate.now(zone))
            summaryTrigger.trySend(Unit)
        }

        scope.launch {
            connectionManager.rawPackets.collect {
                rawPacketDao.insert(RawPacketEntity(timestamp = it.timestamp, characteristic = it.characteristic, hex = it.hex, decoded = it.decoded))
            }
        }

        scope.launch {
            connectionManager.sensorData.collect { data ->
                try {
                    persist(data)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to store $data", e)
                }
            }
        }

        scope.launch {
            for (ignored in summaryTrigger) {
                delay(SUMMARY_DEBOUNCE_MS)
                recomputeDirtyDays()
            }
        }

        val connected = connectionManager.connectionState.map { it is ConnectionState.Connected }.distinctUntilChanged()

        // Periodic auto-sync while connected (the first one right after connecting).
        scope.launch {
            combine(connected, settings.syncIntervalMin) { c, i -> c to i }.collectLatest { (isConnected, intervalMin) ->
                if (isConnected) {
                    delay(INITIAL_SYNC_DELAY_MS)
                    while (isActive) {
                        requestWatchData()
                        delay(intervalMin.coerceAtLeast(1) * 60_000L)
                    }
                }
            }
        }

        // Push profile/display/HR settings on connect and whenever one changes.
        scope.launch {
            combine(connected, settings.watchSettings.debounce(SETTINGS_DEBOUNCE_MS)) { c, w -> c to w }
                .collectLatest { (isConnected, w) -> if (isConnected) pushSettings(w) }
        }
    }

    private fun pushSettings(w: WatchSettings) {
        connectionManager.setUserInfo(w.heightCm, w.weightKg, w.screenTimeoutSec, w.stepGoal, w.liftWrist, w.age, w.gender)
        connectionManager.setDisplayFormat(w.metric, w.is24h)
        connectionManager.setHeartRateMonitoring(w.hrMonitoring)
    }

    private fun requestWatchData() {
        connectionManager.requestBattery()
        connectionManager.requestStepHistory()
        connectionManager.requestHrHistory()
    }

    private suspend fun persist(data: SensorData) {
        when (data) {
            is SensorData.HeartRate -> {
                val ts = data.timestamp ?: System.currentTimeMillis()
                heartRateDao.insert(HeartRateEntity(ts, data.bpm, if (data.live) 0 else 1))
                markDirty(ts)
                if (!data.live) markSynced()
            }
            is SensorData.HeartRateSummary -> {
                // Max/min/avg of the current period; only the average is stored (as a history reading).
                if (data.avgHr in 1..254) {
                    heartRateDao.insert(HeartRateEntity(data.timestamp, data.avgHr, 1))
                    markDirty(data.timestamp)
                    markSynced()
                }
            }
            is SensorData.Battery -> {
                batteryDao.insert(BatteryEntity(System.currentTimeMillis(), data.percent))
                markSynced()
            }
            is SensorData.StepCount -> {
                minuteStepDao.insert(MinuteStepEntity(data.timestamp, data.steps))
                markDirty(data.timestamp)
            }
            is SensorData.StepHistory -> {
                val t = Instant.ofEpochMilli(data.hourTimestamp).atZone(zone)
                stepDao.insert(
                    StepEntity(
                        timestamp = data.hourTimestamp,
                        steps = data.totalSteps,
                        runSteps = data.runSteps,
                        walkSteps = data.walkSteps,
                        year = t.year, month = t.monthValue, day = t.dayOfMonth, hour = t.hour, minute = 0
                    )
                )
                markDirty(data.hourTimestamp)
                markSynced()
            }
            is SensorData.SportStart -> {
                if (workoutDao.getOpen(data.kind) == null) {
                    workoutDao.insert(WorkoutEntity(startTime = System.currentTimeMillis(), endTime = null, sportKind = data.kind, sportName = data.name))
                }
            }
            is SensorData.SportEnd -> {
                val now = System.currentTimeMillis()
                val open = workoutDao.getOpen(data.kind)
                if (open != null) {
                    workoutDao.setEnd(open.id, now)
                } else {
                    workoutDao.insert(WorkoutEntity(startTime = now, endTime = now, sportKind = data.kind, sportName = data.name))
                }
            }
            is SensorData.Firmware, is SensorData.SilentMode, is SensorData.WatchAction -> Unit
        }
    }

    private fun markSynced() = settings.setLastSyncMs(System.currentTimeMillis())

    private fun markDirty(timestamp: Long) {
        dirtyDays.add(Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate())
        summaryTrigger.trySend(Unit)
    }

    private suspend fun recomputeDirtyDays() {
        val days = dirtyDays.toList()
        dirtyDays.removeAll(days.toSet())
        days.forEach { recomputeDay(it) }
        _todaySteps.value = totalStepsFor(LocalDate.now(zone))
        SolarWidget.refresh(context)
    }

    private fun startOf(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun endOf(date: LocalDate) = startOf(date.plusDays(1)) - 1

    /**
     * A day's step total is max(sum of the watch's hourly totals, sum of per-minute increments):
     * hourly totals are authoritative once synced, minute increments cover the time since the last sync.
     */
    private suspend fun totalStepsFor(date: LocalDate): Int {
        val start = startOf(date)
        val end = endOf(date)
        val hourly = stepDao.getTotalSteps(start, end) ?: 0
        val minute = minuteStepDao.getTotal(start, end) ?: 0
        return maxOf(hourly, minute)
    }

    private suspend fun recomputeDay(date: LocalDate) {
        val start = startOf(date)
        val end = endOf(date)
        val steps = totalStepsFor(date)
        val readings = heartRateDao.getListInRange(start, end).filter { it.bpm in 1..254 }
        if (steps == 0 && readings.isEmpty() && minuteStepDao.getCount(start, end) == 0) return

        val resting = readings.filter { it.source != 0 }.map { it.bpm }.sorted().let {
            if (it.isEmpty()) 0 else it[((it.size - 1) * 0.10).toInt()]
        }
        val active = if (minuteStepDao.getCount(start, end) > 0) {
            minuteStepDao.getActiveMinutes(start, end, ACTIVE_MINUTE_STEPS)
        } else {
            steps / 100
        }

        dailySummaryDao.upsert(
            DailySummaryEntity(
                date = date.toString(),
                totalSteps = steps,
                avgHeartRate = if (readings.isEmpty()) 0f else readings.map { it.bpm }.average().toFloat(),
                maxHeartRate = readings.maxOfOrNull { it.bpm } ?: 0,
                minHeartRate = readings.minOfOrNull { it.bpm } ?: 0,
                activeMinutes = active,
                lastUpdated = System.currentTimeMillis(),
                restingHeartRate = resting
            )
        )
    }

    // ---- Connection control (starts/stops the keep-alive service) ----

    fun startScan() = connectionManager.startScan()
    fun stopScan() = connectionManager.stopScan()

    fun connectSaved() {
        if (savedDevice.value == null) return
        WatchConnectionService.start(context)
        connectionManager.connectSaved()
    }

    fun connectToDevice(address: String, name: String?) {
        connectionManager.connectToDevice(address, name)
        WatchConnectionService.start(context)
    }

    fun forgetDevice() {
        connectionManager.forgetDevice()
        WatchConnectionService.stop(context)
    }

    fun disconnect() {
        connectionManager.disconnect()
        WatchConnectionService.stop(context)
    }

    /** Connect to the saved watch if auto-connect is on, the user hasn't disconnected, and we're idle. */
    fun autoConnectIfNeeded() {
        if (savedDevice.value == null || !settings.autoConnect.value) return
        if (connectionManager.isUserDisconnected || !hasBluetoothConnectPermission(context)) return
        val state = connectionState.value
        if (state is ConnectionState.Disconnected || state is ConnectionState.Error) connectSaved()
    }

    fun syncTime() = connectionManager.syncTime()

    fun sendAlert(type: Int, text: String): Boolean = connectionManager.sendAlert(type, text)
    fun setWeather(forecast: WeatherForecast) = connectionManager.setWeather(forecast)

    fun syncAllData() {
        scope.launch {
            _isSyncing.value = true
            connectionManager.syncTime()
            requestWatchData()
            delay(1000)
            _isSyncing.value = false
        }
    }

    fun syncSteps() {
        scope.launch {
            _isSyncing.value = true
            connectionManager.requestStepHistory()
            delay(500)
            _isSyncing.value = false
        }
    }

    fun syncHeartRate() {
        scope.launch {
            _isSyncing.value = true
            connectionManager.requestHrHistory()
            delay(500)
            _isSyncing.value = false
        }
    }

    // ---- Weather ----

    /** Fetches the forecast for [city] and sends it to the watch. Returns true if it was sent. */
    suspend fun updateWeather(city: String): Boolean {
        val time = java.time.LocalTime.now().let { String.format("%02d:%02d", it.hour, it.minute) }
        if (connectionState.value !is ConnectionState.Connected) {
            _weatherStatus.value = "Not sent at $time: the watch isn't connected."
            return false
        }
        val forecast = WeatherClient.fetch(city)
        if (forecast == null) {
            _weatherStatus.value = "Not sent at $time: couldn't find \"${city.trim()}\" or reach the weather service."
            return false
        }
        setWeather(forecast)
        _weatherStatus.value = "Sent at $time: ${forecast.currentTemp}°, high ${forecast.maxTemp}°, low ${forecast.minTemp}°."
        return true
    }

    // ---- Data ----

    /** Deletes everything stored from the watch. Settings and the saved watch are kept. */
    suspend fun deleteAllData() {
        heartRateDao.deleteAll()
        stepDao.deleteAll()
        minuteStepDao.deleteAll()
        batteryDao.deleteAll()
        dailySummaryDao.deleteAll()
        workoutDao.deleteAll()
        rawPacketDao.deleteAll()
        dirtyDays.clear()
        settings.setLastSyncMs(0L)
        _todaySteps.value = 0
        SolarWidget.refresh(context)
    }

    // ---- Inactivity reminder support ----

    suspend fun hasMinuteStepsToday(): Boolean {
        val today = LocalDate.now(zone)
        return minuteStepDao.getCount(startOf(today), endOf(today)) > 0
    }

    suspend fun movingMinutesSince(sinceTs: Long): Int = minuteStepDao.getMovingMinutes(sinceTs, Long.MAX_VALUE)

    // ---- Raw packets ----

    suspend fun getRawPacketsSince(sinceTs: Long): List<RawPacketEntity> = rawPacketDao.getSince(sinceTs)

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

    fun observeWorkouts(limit: Int = 100): Flow<List<WorkoutEntity>> = workoutDao.getRecent(limit)

    fun observeWorkoutsBetween(startTs: Long, endTs: Long): Flow<List<WorkoutEntity>> =
        workoutDao.observeInRange(startTs, endTs)

    suspend fun heartRatesBetween(startTs: Long, endTs: Long): List<HeartRateEntity> =
        heartRateDao.getListInRange(startTs, endTs)

    suspend fun minuteStepsBetween(startTs: Long, endTs: Long): List<MinuteStepEntity> =
        minuteStepDao.getListInRange(startTs, endTs)

    suspend fun workoutSummary(workout: WorkoutEntity): WorkoutSummary {
        val now = System.currentTimeMillis()
        val end = workout.endTime ?: now
        val hr = heartRateDao.getListInRange(workout.startTime, end)
        val steps = minuteStepDao.getListInRange(workout.startTime, end)
        return WorkoutSummary(workout, workoutStats(workout, hr, steps, now), hr)
    }

    suspend fun getTodayStats(): TodayStats {
        val today = LocalDate.now(zone)
        val startOfDay = startOf(today)
        val now = System.currentTimeMillis()

        return TodayStats(
            totalSteps = totalStepsFor(today),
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
            daysTracked = dailySummaryDao.getDayCount()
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

    private companion object {
        const val TAG = "SensorRepository"
        const val RAW_PACKET_RETENTION_MS = 14L * 24 * 60 * 60 * 1000
        const val SUMMARY_DEBOUNCE_MS = 1_000L
        const val INITIAL_SYNC_DELAY_MS = 2_000L
        const val SETTINGS_DEBOUNCE_MS = 500L
        const val ACTIVE_MINUTE_STEPS = 60
    }
}
