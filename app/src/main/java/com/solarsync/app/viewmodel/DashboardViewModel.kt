package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.StepHistogram
import com.solarsync.app.health.ConnectionHealthMonitor
import com.solarsync.app.health.needsHealthBanner
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.domain.stepHistogram
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: SensorRepository,
    private val settings: SettingsRepository,
    private val health: ConnectionHealthMonitor
) : ViewModel() {

    val connectionState = repository.connectionState
    val batteryLevel = repository.batteryLevel
    val isSyncing = repository.isSyncing
    val discoveredDevices = repository.discoveredDevices
    val savedDevice = repository.savedDevice
    val lastSyncMs = repository.lastSyncMs

    /** Decoded nights of the last 30 days, oldest first. */
    val nights: StateFlow<List<SleepNight>> = repository
        .sleepFramesSince(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
        .map { com.solarsync.app.domain.SleepDecoder.decodeNights(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** Asleep minutes of the latest decoded night, null when nothing is decoded. */
    val lastNightAsleepMin: StateFlow<Int?> = nights
        .map { it.lastOrNull()?.asleepMin }
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    private val bannerDismissed = MutableStateFlow(false)

    /** The "Android may close the connection" banner: a saved watch, a likely problem, and not dismissed this session. */
    val showHealthBanner: StateFlow<Boolean> =
        combine(health.items, savedDevice, bannerDismissed) { items, device, dismissed ->
            !dismissed && items != null && needsHealthBanner(items, hasWatch = device != null)
        }.stateIn(viewModelScope, WhileUiSubscribed, false)

    fun refreshHealth() = health.refresh()
    fun dismissHealthBanner() { bannerDismissed.value = true }

    val stepGoal = settings.stepGoal
    val heightCm = settings.heightCm
    val weightKg = settings.weightKg
    val metric = settings.metric
    val alarms = settings.alarms

    /** Today's date; changes at midnight while the app is open. */
    val today: StateFlow<LocalDate> = todayFlow()
        .stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    /** The day picked on Today; null means today, so the screen follows midnight. */
    private val pickedDate = MutableStateFlow<LocalDate?>(null)

    /** The day the screen shows. */
    val selectedDate: StateFlow<LocalDate> = combine(today, pickedDate) { t, p -> if (p == null || p.isAfter(t)) t else p }
        .stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    fun selectDate(date: LocalDate) { pickedDate.value = if (date == today.value) null else date }

    /** The selected day's heart readings, oldest first. */
    val dayHeart: StateFlow<List<HeartRateEntity>> = selectedDate
        .flatMapLatest { repository.getHeartRateRange(it.startMillis(), it.endMillis()) }
        .throttleLatest(READINGS_THROTTLE_MS)
        .map { list -> list.sortedBy { it.timestamp } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** The selected day's steps through the day: half hours from per-minute steps, else the watch's hourly rows. */
    val stepHistogram: StateFlow<StepHistogram> = selectedDate
        .flatMapLatest { date ->
            combine(repository.getStepRange(date.startMillis(), date.endMillis()), repository.todaySteps) { rows, _ -> rows }
                .mapLatest { rows -> stepHistogram(repository.minuteStepsBetween(date.startMillis(), date.endMillis()), rows) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, StepHistogram.Empty)

    /** Null until the first load, so the screen doesn't flash its empty state. */
    val todayStats: StateFlow<SensorRepository.TodayStats?> =
        combine(
            selectedDate,
            repository.todaySteps,
            dayHeart.map { it.size }.distinctUntilChanged(),
            ticker(STATS_REFRESH_MS)
        ) { date, _, _, _ -> date }
            .mapLatest { repository.getTodayStats(it) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, WhileUiSubscribed, null)

    /** Recent daily_summary rows, newest first: the week and month step bars. */
    val summaries: StateFlow<List<DailySummaryEntity>> = repository.getDailySummaries(SUMMARY_DAYS)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** The selected day's row from daily_summary: active minutes and resting heart rate. */
    val todaySummary: StateFlow<DailySummaryEntity?> = selectedDate
        .flatMapLatest { repository.observeDailySummary(it) }
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    val todayWorkouts: StateFlow<List<WorkoutEntity>> = selectedDate
        .flatMapLatest { repository.observeWorkoutsBetween(it.startMillis(), it.endMillis()) }
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** The newest workout on any day, for "Last: …" when the selected day has none. */
    val lastWorkout: StateFlow<WorkoutEntity?> = repository.observeWorkouts(1)
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    fun startScan() = repository.startScan()
    fun stopScan() = repository.stopScan()
    fun connectSaved() = repository.connectSaved()
    fun connectToDevice(address: String, name: String?) = repository.connectToDevice(address, name)
    fun forgetDevice() = repository.forgetDevice()
    fun disconnect() = repository.disconnect()
    fun syncAllData() = repository.syncAllData()
    fun syncTime() = repository.syncTime()

    private companion object {
        const val SUMMARY_DAYS = 31
        const val READINGS_THROTTLE_MS = 1_000L
        const val STATS_REFRESH_MS = 60_000L
    }
}
