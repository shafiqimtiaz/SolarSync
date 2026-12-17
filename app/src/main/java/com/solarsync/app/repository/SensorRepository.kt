package com.solarsync.app.repository

import android.content.Context
import android.util.Log
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.BindCode
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.RangeWakeup
import com.solarsync.app.ble.RangeWakeupPolicy
import com.solarsync.app.ble.SensorData
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.ble.WeatherForecast
import com.solarsync.app.ble.WeatherForecast7Day
import com.solarsync.app.ble.hasBluetoothConnectPermission
import com.solarsync.app.ble.hasBluetoothScanPermission
import com.solarsync.app.data.dao.*
import com.solarsync.app.data.entity.*
import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.domain.HOUR_MS
import com.solarsync.app.domain.MAX_VALID_BPM
import com.solarsync.app.domain.OUTDOOR_SPORT_KIND
import com.solarsync.app.domain.WALK_SPORT_KIND
import com.solarsync.app.domain.WALK_SPORT_NAME
import com.solarsync.app.domain.OUTDOOR_SPORT_NAME
import com.solarsync.app.domain.MIN_VALID_BPM
import com.solarsync.app.domain.SleepReplyFilter
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.sanitizeBpm
import com.solarsync.app.domain.sanitizeHourlySteps
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.domain.workoutStats
import com.solarsync.app.health.CompanionAssociations
import com.solarsync.app.service.SyncAlarm
import com.solarsync.app.service.WatchConnectionService
import com.solarsync.app.weather.PhoneLocation
import com.solarsync.app.weather.WeatherClient
import com.solarsync.app.widget.SolarWidget
import com.solarsync.app.settings.SettingsRepository
import com.solarsync.app.settings.WatchSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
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
    private val liveStepsDao: LiveStepsDao,
    private val sleepFrameDao: SleepFrameDao,
    private val connectionManager: HaylouConnectionManager,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val syncAlarm: SyncAlarm,
    private val companion: CompanionAssociations,
    private val rangeWakeup: RangeWakeup
) {
    val connectionState = connectionManager.connectionState
    val isConnected: Flow<Boolean> = connectionState.map { it is ConnectionState.Connected }.distinctUntilChanged()
    val batteryLevel = connectionManager.batteryLevel
    val discoveredDevices = connectionManager.discoveredDevices
    val savedDevice = connectionManager.savedDevice
    val silentMode = connectionManager.silentMode
    val firmwareVersion = connectionManager.firmwareVersion
    val watchModel = connectionManager.watchModel
    val settingAcks = connectionManager.settingAcks
    val bindState = connectionManager.bindState
    val watchFaceInfo = connectionManager.watchFaceInfo
    val watchFaceChosen = connectionManager.chosenFace
    val mtu = connectionManager.mtu

    /** Raw LS05-1 sleep frames (0x1D/0x1E) as captured, newest first. */
    val sleepFrames: Flow<List<SleepFrameEntity>> = sleepFrameDao.getRecent(100)
    val sleepFrameCount: Flow<Int> = sleepFrameDao.getCount()

    /** Frames received since [fromMs], oldest first, for the sleep decoder. */
    fun sleepFramesSince(fromMs: Long): Flow<List<SleepFrameEntity>> = sleepFrameDao.getSince(fromMs)

    /** Pulses from the watch (find phone, music, hang up). */
    val watchActions: Flow<SensorData.WatchAction> = connectionManager.sensorData.filterIsInstance()

    val unknownPacketCount: Flow<Int> = rawPacketDao.unknownCount().catch { emit(0) }

    /** When watch data last arrived (epoch ms, 0 = never). */
    val lastSyncMs: StateFlow<Long> = settings.lastSyncMs

    private val sleepReplyFilter = SleepReplyFilter<SleepFrameEntity>()

    private val _weatherStatus = MutableStateFlow<String?>(null)
    /** Result of the last weather update, in words. */
    val weatherStatus: StateFlow<String?> = _weatherStatus.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _liveHeartRate = MutableStateFlow<Int?>(null)
    /** The latest heart rate from the watch (live or saved), used by the rules engine. */
    val liveHeartRate: StateFlow<Int?> = _liveHeartRate.asStateFlow()

    private val _todaySteps = MutableStateFlow(0)
    /** Today's step total (see [totalStepsFor]); refreshed after every data change. */
    val todaySteps: StateFlow<Int> = _todaySteps.asStateFlow()

    /** Days whose daily_summary needs recomputing. */
    private val dirtyDays = ConcurrentHashMap.newKeySet<LocalDate>()
    private val summaryTrigger = Channel<Unit>(Channel.CONFLATED)

    private val zone get() = ZoneId.systemDefault()

    /** Raw packets waiting to be written; see [flushRawPackets]. */
    private val rawBuffer = Channel<RawPacketEntity>(Channel.UNLIMITED)

    /** Widget redraw requests; at most one redraw per [WIDGET_MIN_INTERVAL_MS]. */
    private val widgetTrigger = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            rawPacketDao.deleteOlderThan(System.currentTimeMillis() - RAW_PACKET_RETENTION_MS)
            rawPacketDao.trimToNewest(RAW_PACKET_MAX_ROWS)
            dailySummaryDao.getDataHourBuckets()
                .flatMapTo(HashSet()) { bucket ->
                    // An hour bucket is UTC-aligned; in zones with :30 offsets it can straddle local midnight.
                    val start = bucket * HOUR_MS
                    listOf(start, start + HOUR_MS - 1).map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                }
                .let { dirtyDays.addAll(it) }
            dirtyDays.add(LocalDate.now(zone))
            summaryTrigger.trySend(Unit)
        }

        // "Today" rolls over at midnight even if no packet arrives: recompute the new day and the totals.
        scope.launch {
            todayFlow().collect { date ->
                dirtyDays.add(date)
                summaryTrigger.trySend(Unit)
            }
        }

        // Bluetooth switched back on: reconnect if there is a saved watch and auto-connect is enabled.
        scope.launch { connectionManager.bluetoothTurnedOn.collect { autoConnectIfNeeded() } }

        // Keep a range scan armed while a saved watch is on but not connected, so Android wakes the app later.
        // The scan is a fallback for phones where the companion association is missing or not woken.
        scope.launch {
            combine(connectionManager.connectionState, connectionManager.savedDevice) { state, device -> state to device }
                .distinctUntilChanged()
                .collect { (state, device) ->
                    val linked = state is ConnectionState.Connected || state is ConnectionState.ConnectedUnknownProtocol
                    val shouldScan = RangeWakeupPolicy.shouldScan(
                        hasWatch = device != null,
                        connected = linked,
                        userDisconnected = connectionManager.isUserDisconnected,
                        mayScan = hasBluetoothScanPermission(context)
                    )
                    if (shouldScan && device != null) {
                        rangeWakeup.arm(device.address)
                    } else {
                        rangeWakeup.disarm()
                    }
                }
        }

        scope.launch {
            connectionManager.rawPackets.collect {
                rawBuffer.trySend(RawPacketEntity(timestamp = it.timestamp, characteristic = it.characteristic, hex = it.hex, decoded = it.decoded))
            }
        }
        scope.launch { flushRawPackets() }
        scope.launch {
            for (ignored in widgetTrigger) {
                SolarWidget.refresh(context)
                delay(WIDGET_MIN_INTERVAL_MS)
            }
        }
        // Once a sync goes quiet, redraw at once instead of waiting out the throttle above.
        scope.launch {
            settings.lastSyncMs.drop(1).debounce(SYNC_SETTLE_MS).collect {
                try {
                    SolarWidget.refresh(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Widget refresh failed", e)
                }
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
                try {
                    recomputeDirtyDays()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Daily summary recompute failed", e)
                }
            }
        }

        // Periodic auto-sync while connected (the first one right after connecting).
        scope.launch {
            combine(isConnected, settings.syncIntervalMin) { c, i -> c to i }.collectLatest { (isConnected, intervalMin) ->
                if (isConnected) {
                    syncAlarm.schedule(intervalMin) // also re-times the backup alarm when the interval changes
                    delay(INITIAL_SYNC_DELAY_MS)
                    while (isActive) {
                        requestWatchData()
                        delay(intervalMin.coerceAtLeast(1) * 60_000L)
                    }
                }
            }
        }

        val bound = connectionManager.bindState
            .map { it == BindCode.ALREADY_BOUND || it == BindCode.CONFIRMED }
            .distinctUntilChanged()

        // Push profile/display/HR settings on connect (LS05-1: once bound) and whenever one changes.
        scope.launch {
            combine(isConnected, bound, settings.watchSettings.debounce(SETTINGS_DEBOUNCE_MS), settings.watchLanguage) { c, b, w, language ->
                if (c && (b || connectionManager.watchModel.value != WatchModel.LS05_1)) w to language else null
            }.collectLatest { pending -> if (pending != null) pushSettings(pending.first, pending.second) }
        }

        // LS05-1 alarms: sent once the bind is accepted on each connection, and again on every change.
        scope.launch {
            combine(isConnected, bound, settings.alarms.debounce(SETTINGS_DEBOUNCE_MS)) { c, b, alarms -> (c && b) to alarms }
                .collectLatest { (ready, alarms) -> if (ready) pushAlarms(alarms) }
        }
        // LS05-1 sit-too-long reminder and watch Do Not Disturb (the phone's quiet hours).
        scope.launch {
            combine(isConnected, bound, settings.sedentary) { c, b, r -> if (c && b) r else null }
                .collectLatest { r ->
                    if (r != null) {
                        connectionManager.setSedentaryReminder(
                            r.enabled, r.intervalMin, r.startMin / 60, r.startMin % 60, r.endMin / 60, r.endMin % 60, r.skipLunch
                        )
                    }
                }
        }
        scope.launch {
            combine(isConnected, bound, settings.quietHoursEnabled, settings.quietStartMin, settings.quietEndMin) { c, b, on, start, end ->
                if (c && b) Triple(on, start, end) else null
            }.collectLatest { q ->
                if (q != null) connectionManager.setWatchDoNotDisturb(q.first, q.second / 60, q.second % 60, q.third / 60, q.third % 60)
            }
        }
    }

    /** Writes buffered raw packets in one transaction per 50 packets or per 2 s, whichever comes first. */
    private suspend fun flushRawPackets() {
        while (true) {
            val batch = ArrayList<RawPacketEntity>(RAW_BATCH_MAX)
            batch.add(rawBuffer.receive())
            withTimeoutOrNull(RAW_FLUSH_MS) {
                while (batch.size < RAW_BATCH_MAX) batch.add(rawBuffer.receive())
            }
            try {
                rawPacketDao.insertAll(batch)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to store ${batch.size} raw packets", e)
            }
        }
    }

    private fun pushSettings(w: WatchSettings, chosenLanguage: Int?) {
        val languageId = chosenLanguage ?: Ls05Protocol.languageIdFor(Locale.getDefault().language)
        connectionManager.setUserInfo(
            w.heightCm, w.weightKg, w.screenTimeoutSec, w.stepGoal, w.liftWrist, w.age, w.gender, languageId, w.metric,
            hrHigh = if (w.hrHighAlert > 0) w.hrHighAlert else 255, hrLow = w.hrLowAlert, lostWarning = w.lostWarning
        )
        connectionManager.setDisplayFormat(w.metric, w.is24h)
        connectionManager.setHeartRateMonitoring(w.hrMonitoring)
    }

    private fun pushAlarms(alarms: List<AlarmSlot>) {
        alarms.filter { settings.isAlarmSaved(it.slot) }.forEach { alarm ->
            if (alarm.enabled && alarm.repeatMask != 0) setAlarm(alarm) else disableAlarm(alarm.slot)
        }
    }

    /**
     * Time, battery, steps and sleep. [stepDays] of step history: today on a periodic sync (past
     * days only change while disconnected, and a reconnect fetches them), a week on pull to refresh.
     */
    private fun requestWatchData(stepDays: Int = 1) {
        when (connectionManager.watchModel.value) {
            WatchModel.LS05_1 -> {
                // LS05-1: battery 0x03, live steps 0x09, hourly step history 0x0A, sleep 0x1D. No HR-history pull exists on LS05-1; HR arrives as
                // live 0x16 readings and 0x18 pushes during a measurement. The time is set each sync so DST shifts reach the watch.
                connectionManager.syncTime()
                connectionManager.requestBattery()
                connectionManager.requestLiveSteps()
                connectionManager.requestSleepHistory()
                connectionManager.requestStepHistory(stepDays)
            }
            WatchModel.LS02 -> {
                connectionManager.syncTime()
                connectionManager.requestBattery()
                connectionManager.requestStepHistory()
                connectionManager.requestHrHistory()
            }
            WatchModel.UNKNOWN -> connectionManager.requestBattery() // refused until identified
        }
    }

    private suspend fun persist(data: SensorData) {
        when (data) {
            is SensorData.HeartRate -> {
                val bpm = sanitizeBpm(data.bpm) ?: return
                val ts = data.timestamp ?: System.currentTimeMillis()
                heartRateDao.insert(HeartRateEntity(ts, bpm, if (data.live) 0 else 1))
                if (data.timestamp == null || data.timestamp >= System.currentTimeMillis() - FRESH_BPM_MS) {
                    _liveHeartRate.value = bpm
                }
                markDirty(ts)
                if (!data.live) markSynced()
            }
            is SensorData.HeartRateSummary -> {
                // Max/min/avg of the current period; only the average is stored (as a history reading).
                val avg = sanitizeBpm(data.avgHr)
                if (avg != null) {
                    heartRateDao.insert(HeartRateEntity(data.timestamp, avg, 1))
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
            is SensorData.LiveSteps -> {
                // LS05-1 cumulative total for the day: upsert by date, never added to the
                // hourly sum (that would double-count). totalStepsFor takes the max.
                val date = Instant.ofEpochMilli(data.dateTimestamp).atZone(zone).toLocalDate().toString()
                liveStepsDao.upsert(
                    LiveStepsEntity(date, data.walkSteps, data.runSteps, data.totalSteps, System.currentTimeMillis())
                )
                markDirty(data.dateTimestamp)
                markSynced()
            }
            is SensorData.UndecodedHistory -> {
                // Step-history frames that did not decode: already in raw_packets.
                if (data.kind == SensorData.UndecodedHistory.Kind.SLEEP_HEADER ||
                    data.kind == SensorData.UndecodedHistory.Kind.SLEEP_RECORD
                ) {
                    val frame = SleepFrameEntity(timestamp = System.currentTimeMillis(), kind = data.kind.name, hex = data.hex)
                    sleepReplyFilter.accept(frame, frame.hex).forEach { sleepFrameDao.insert(it) }
                    markSynced()
                }
            }
            is SensorData.StepHistory -> {
                val t = Instant.ofEpochMilli(data.hourTimestamp).atZone(zone)
                stepDao.insert(
                    StepEntity(
                        timestamp = data.hourTimestamp,
                        steps = sanitizeHourlySteps(data.totalSteps),
                        runSteps = sanitizeHourlySteps(data.runSteps),
                        walkSteps = sanitizeHourlySteps(data.walkSteps),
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
            is SensorData.Firmware, is SensorData.SilentMode, is SensorData.WatchAction,
            is SensorData.BindReply, is SensorData.WatchFaceInfo -> Unit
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
        widgetTrigger.trySend(Unit)
    }

    private fun startOf(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun endOf(date: LocalDate) = startOf(date.plusDays(1)) - 1

    /**
     * A day's step total is max(sum of the watch's hourly totals, sum of per-minute increments,
     * LS05-1 live-steps cumulative total): hourly totals are authoritative once synced, minute
     * increments cover the time since the last sync, live steps cover today on LS05-1.
     */
    private suspend fun totalStepsFor(date: LocalDate): Int {
        val start = startOf(date)
        val end = endOf(date)
        val hourly = stepDao.getTotalSteps(start, end) ?: 0
        val minute = minuteStepDao.getTotal(start, end) ?: 0
        val live = liveStepsDao.getByDate(date.toString())?.totalSteps ?: 0
        return maxOf(hourly, minute, live)
    }

    private suspend fun recomputeDay(date: LocalDate) {
        val start = startOf(date)
        val end = endOf(date)
        val steps = totalStepsFor(date)
        val readings = heartRateDao.getListInRange(start, end).filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM }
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
        syncAlarm.schedule(settings.syncIntervalMin.value)
        // Phase 1: (re)start presence observation on every connect — boot, app open and
        // service restart all flow through here, so a killed process gets woken again when
        // the watch reappears (companion observation, or the PendingIntent scan fallback).
        val address = savedDevice.value?.address
        if (address != null) scope.launch { companion.startObserving(address) }
    }

    fun connectToDevice(address: String, name: String?) {
        connectionManager.connectToDevice(address, name)
        WatchConnectionService.start(context)
    }

    fun forgetDevice() {
        val address = savedDevice.value?.address
        rangeWakeup.disarm()
        connectionManager.forgetDevice()
        WatchConnectionService.stop(context)
        syncAlarm.cancel()
        if (address != null) scope.launch {
            // Order matters: removeBond needs the association id, disassociate deletes it.
            // On Android 16+ this also unpairs the watch from Bluetooth; older phones keep
            // the bond (graceful fallback: the user can remove it in Bluetooth settings).
            val bond = companion.removeBond(address)
            Log.i(TAG, "Forget watch: removeBond=$bond")
            companion.disassociate(address)
        }
    }

    fun disconnect() {
        connectionManager.disconnect()
        WatchConnectionService.stop(context)
        syncAlarm.cancel()
    }

    /** Connect to the saved watch if auto-connect is on, the user hasn't disconnected, and we're idle. */
    fun autoConnectIfNeeded() {
        if (savedDevice.value == null || !settings.autoConnect.value) return
        if (connectionManager.isUserDisconnected || !hasBluetoothConnectPermission(context)) return
        val state = connectionState.value
        if (state is ConnectionState.Disconnected || state is ConnectionState.Error) connectSaved()
    }

    /**
     * Reconnects now when the saved watch should be connected but is not (also skips a reconnect back-off).
     * Same conditions as [autoConnectIfNeeded].
     */
    private fun reconnectNow() {
        if (savedDevice.value == null || !settings.autoConnect.value) return
        if (connectionManager.isUserDisconnected || !hasBluetoothConnectPermission(context)) return
        val state = connectionState.value
        if (state is ConnectionState.Disconnected || state is ConnectionState.Error || state is ConnectionState.Reconnecting) connectSaved()
    }

    /** Android says the associated watch is in range (see WatchPresenceService). */
    fun onWatchInRange(address: String?) {
        val saved = savedDevice.value ?: return
        if (address != null && !saved.address.equals(address, ignoreCase = true)) return
        reconnectNow()
    }

    /** The backup alarm fired: schedule the next one, then sync if connected or try to reconnect. */
    fun onSyncAlarm() {
        if (savedDevice.value == null || connectionManager.isUserDisconnected) return
        val intervalMin = settings.syncIntervalMin.value
        syncAlarm.schedule(intervalMin)
        if (connectionState.value is ConnectionState.Connected) {
            // The in-service loop normally did this already.
            val due = System.currentTimeMillis() - settings.lastSyncMs.value >= intervalMin * 60_000L * 9 / 10
            if (due) requestWatchData()
        } else {
            reconnectNow()
        }
    }

    fun syncTime() = connectionManager.syncTime()

    fun sendAlert(type: Int, text: String): Boolean = connectionManager.sendAlert(type, text)
    fun setWeather(forecast: WeatherForecast) = connectionManager.setWeather(forecast)
    fun setWeather7Day(forecast: WeatherForecast7Day) = connectionManager.setWeather7Day(forecast)

    /** Pull to refresh: time, battery, steps, sleep, a heart rate measurement and weather. */
    fun syncAllData() {
        scope.launch {
            _isSyncing.value = true
            requestWatchData(stepDays = HaylouConnectionManager.STEP_HISTORY_DAYS)
            // LS05-1 has no HR history pull: start a measurement; readings stream in as 0x16/0x18.
            if (connectionManager.watchModel.value == WatchModel.LS05_1) connectionManager.requestLiveHeartRate()
            if (settings.weatherEnabled.value) updateWeather(settings.weatherCity.value)
            delay(1000)
            _isSyncing.value = false
        }
    }

    /** LS05-1 only: set/disable an alarm slot, query the watch face. */
    fun setAlarm(alarm: AlarmSlot) = connectionManager.setAlarm(alarm)
    fun disableAlarm(slot: Int) = connectionManager.disableAlarm(slot)
    fun queryWatchFace() = connectionManager.queryWatchFace()
    fun findWatch(start: Boolean) = connectionManager.findWatch(start)
    val watchFaceUploadState = connectionManager.uploadState
    val watchFaceUploadFrames = connectionManager.uploadFrames
    fun chooseWatchFaceFile(name: String, bytes: ByteArray) = connectionManager.chooseWatchFaceFile(name, bytes)
    fun clearWatchFaceUpload() = connectionManager.clearWatchFaceUpload()
    fun startWatchFaceUpload() = connectionManager.startWatchFaceUpload()
    fun cancelWatchFaceUpload() = connectionManager.cancelWatchFaceUpload()
    fun retryBind() = connectionManager.bind()

    // ---- Weather ----

    /**
     * Fetches the forecast for [city], or for the phone's last known location when [city] is
     * blank, and sends it to the watch. Returns true if it was sent.
     */
    suspend fun updateWeather(city: String): Boolean {
        val time = java.time.LocalTime.now().let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
        if (connectionState.value !is ConnectionState.Connected) {
            _weatherStatus.value = "Not sent at $time: the watch isn't connected."
            return false
        }
        val place = if (city.isBlank()) {
            PhoneLocation.lastKnown(context) ?: run {
                _weatherStatus.value = "Not sent at $time: no phone location yet. Allow location or type a city."
                return false
            }
        } else null
        val where = place?.let { "your location" } ?: "\"${city.trim()}\""
        if (connectionManager.watchModel.value == WatchModel.LS05_1) {
            val forecast7 = place?.let { WeatherClient.fetch7DayAt(it.latitude, it.longitude, it.name) } ?: WeatherClient.fetch7Day(city)
            if (forecast7 == null) {
                _weatherStatus.value = "Not sent at $time: couldn't find $where or reach the weather service."
                return false
            }
            setWeather7Day(forecast7)
            _weatherStatus.value = "Sent at $time: ${forecast7.currentTemp}°, high ${forecast7.maxTemp}°, low ${forecast7.minTemp}° (7-day)."
            return true
        }
        val forecast = place?.let { WeatherClient.fetchAt(it.latitude, it.longitude) } ?: WeatherClient.fetch(city)
        if (forecast == null) {
            _weatherStatus.value = "Not sent at $time: couldn't find $where or reach the weather service."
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
        liveStepsDao.deleteAll()
        sleepFrameDao.deleteAll()
        dirtyDays.clear()
        settings.setLastSyncMs(0L)
        _todaySteps.value = 0
        SolarWidget.refresh(context) // not throttled: the widget must not keep showing deleted data
    }

    // ---- Inactivity reminder support ----

    suspend fun hasMinuteStepsToday(): Boolean {
        val today = LocalDate.now(zone)
        return minuteStepDao.getCount(startOf(today), endOf(today)) > 0
    }

    suspend fun movingMinutesSince(sinceTs: Long): Int = minuteStepDao.getMovingMinutes(sinceTs, Long.MAX_VALUE)

    /** Minutes since the last step the watch reported; 0 when there is no step data at all. */
    suspend fun minutesWithoutSteps(): Int {
        val last = minuteStepDao.getLatestTimestamp() ?: return 0
        return ((System.currentTimeMillis() - last) / 60_000L).toInt().coerceAtLeast(0)
    }

    // ---- Raw packets ----

    /** The newest [limit] packets since [sinceTs], oldest first. */
    suspend fun getRawPacketsSince(sinceTs: Long, limit: Int = RAW_EXPORT_LIMIT): List<RawPacketEntity> =
        rawPacketDao.getRecentSince(sinceTs, limit).asReversed()

    // Queries for UI. Room runs them on its own executor; a failing query logs and emits an empty result
    // instead of crashing the collecting screen.
    private fun <T> Flow<T>.safe(fallback: T): Flow<T> =
        catch { e ->
            Log.w(TAG, "Query failed", e)
            emit(fallback)
        }

    fun getRecentHeartRates(limit: Int = 100): Flow<List<HeartRateEntity>> =
        heartRateDao.getRecent(limit).safe(emptyList())

    fun getHeartRateRange(startTs: Long, endTs: Long): Flow<List<HeartRateEntity>> =
        heartRateDao.getInRange(startTs, endTs).safe(emptyList())

    fun getStepRange(startTs: Long, endTs: Long): Flow<List<StepEntity>> =
        stepDao.getInRange(startTs, endTs).safe(emptyList())

    fun getBatteryHistory(startTs: Long, endTs: Long): Flow<List<BatteryEntity>> =
        batteryDao.getInRange(startTs, endTs).safe(emptyList())

    fun getLatestBattery(): Flow<BatteryEntity?> = batteryDao.getLatest().safe(null)

    fun getDailySummaries(limit: Int = 30): Flow<List<DailySummaryEntity>> =
        dailySummaryDao.getRecent(limit).safe(emptyList())

    fun observeDailySummary(date: LocalDate): Flow<DailySummaryEntity?> =
        dailySummaryDao.observeByDate(date.toString()).safe(null)

    fun observeWorkouts(limit: Int = 100): Flow<List<WorkoutEntity>> = workoutDao.getRecent(limit).safe(emptyList())

    /** The phone-recorded workout that is still running, if any. */
    fun observeOpenOutdoorWorkout(): Flow<WorkoutEntity?> = workoutDao.observeOpen(OUTDOOR_SPORT_KIND).safe(null)

    suspend fun getOpenOutdoorWorkout(): WorkoutEntity? = workoutDao.getOpenAny(OUTDOOR_SPORT_KIND)

    /** Inserts the workout row and returns its id. The service adds the track points. */
    suspend fun startOutdoorWorkout(): Long = workoutDao.insert(
        WorkoutEntity(
            startTime = System.currentTimeMillis(),
            endTime = null,
            sportKind = OUTDOOR_SPORT_KIND,
            sportName = OUTDOOR_SPORT_NAME
        )
    )

    suspend fun finishWorkout(id: Long) = workoutDao.setEnd(id, System.currentTimeMillis())

    /** Removes the workout row. Heart rate and steps stay: they belong to the day, not the workout. */
    suspend fun deleteWorkout(id: Long) = workoutDao.delete(id)

    /** Puts a deleted workout back under its old id. */
    suspend fun restoreWorkout(workout: WorkoutEntity) = workoutDao.insert(workout)

    suspend fun renameWorkout(id: Long, name: String) = workoutDao.rename(id, name)

    /** Saves a step-heavy hour as a walk, trimmed to the minutes with steps when the watch sent them. */
    suspend fun saveWalk(hourStartMs: Long): Long {
        val hourEnd = hourStartMs + 60 * 60_000L
        val moving = minuteStepDao.getListInRange(hourStartMs, hourEnd - 1).filter { it.steps > 0 }
        val start = moving.minOfOrNull { it.timestamp } ?: hourStartMs
        val end = moving.maxOfOrNull { it.timestamp + 60_000L } ?: hourEnd
        return workoutDao.insert(WorkoutEntity(startTime = start, endTime = end, sportKind = WALK_SPORT_KIND, sportName = WALK_SPORT_NAME))
    }

    fun observeWorkoutsBetween(startTs: Long, endTs: Long): Flow<List<WorkoutEntity>> =
        workoutDao.observeInRange(startTs, endTs).safe(emptyList())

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

    /** Totals for [date] (today by default), up to now. Aggregates run inside SQLite, off the main thread. */
    suspend fun getTodayStats(date: LocalDate = LocalDate.now(zone)): TodayStats {
        val startOfDay = startOf(date)
        val until = minOf(System.currentTimeMillis(), endOf(date))
        return TodayStats(
            totalSteps = totalStepsFor(date),
            avgHeartRate = heartRateDao.getAverage(startOfDay, until) ?: 0f,
            maxHeartRate = heartRateDao.getMax(startOfDay, until) ?: 0,
            minHeartRate = heartRateDao.getMin(startOfDay, until) ?: 0,
            runSteps = stepDao.getTotalRunSteps(startOfDay, until) ?: 0,
            walkSteps = stepDao.getTotalWalkSteps(startOfDay, until) ?: 0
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
        const val RAW_PACKET_RETENTION_MS = 14 * DAY_MS
        /** Row cap for the raw_packets table (Bluetooth dump storage); see RawPacketDao.trimToNewest. */
        const val RAW_PACKET_MAX_ROWS = 20_000
        const val SUMMARY_DEBOUNCE_MS = 1_000L
        const val INITIAL_SYNC_DELAY_MS = 2_000L
        const val SETTINGS_DEBOUNCE_MS = 500L
        const val ACTIVE_MINUTE_STEPS = 60
        const val FRESH_BPM_MS = 30L * 60 * 1000
        const val RAW_EXPORT_LIMIT = 20_000
        const val RAW_BATCH_MAX = 50
        const val RAW_FLUSH_MS = 2_000L
        const val WIDGET_MIN_INTERVAL_MS = 60_000L
        const val SYNC_SETTLE_MS = 5_000L
    }
}
