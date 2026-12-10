package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.HeartSeries
import com.solarsync.app.domain.TodayLayout
import com.solarsync.app.health.ConnectionHealthMonitor
import com.solarsync.app.health.needsHealthBanner
import com.solarsync.app.domain.cumulativeSteps
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.goalStreak
import com.solarsync.app.domain.heartSeries
import com.solarsync.app.domain.startMillis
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

    /** Asleep minutes of the latest decoded night, null when nothing is decoded. */
    val lastNightAsleepMin: StateFlow<Int?> = repository
        .sleepFramesSince(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
        .map { com.solarsync.app.domain.SleepDecoder.decodeNights(it).lastOrNull()?.asleepMin }
        .flowOn(Dispatchers.Default)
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

    val todayLayout: StateFlow<TodayLayout> = settings.todayLayout
        .map { TodayLayout.decode(it) }
        .stateIn(viewModelScope, WhileUiSubscribed, TodayLayout.decode(settings.todayLayout.value))

    fun setTodayLayout(layout: TodayLayout) = settings.setTodayLayout(layout.encode())

    /** Today's date; changes at midnight while the app is open. */
    val today: StateFlow<LocalDate> = todayFlow()
        .stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    private val heartToday = today.flatMapLatest { repository.getHeartRateRange(it.startMillis(), it.endMillis()) }

    /** Today's heart readings boiled down to a sparkline, the number of hours covered and a count. */
    val heartSeries: StateFlow<HeartSeries> = heartToday
        .throttleLatest(READINGS_THROTTLE_MS)
        .map { heartSeries(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, HeartSeries.Empty)

    /** Running step total through the day, one point per hourly row. */
    val stepSpark: StateFlow<List<Float>> = today
        .flatMapLatest { repository.getStepRange(it.startMillis(), it.endMillis()) }
        .map { cumulativeSteps(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** Null until the first load, so the screen doesn't flash its empty state. */
    val todayStats: StateFlow<SensorRepository.TodayStats?> =
        combine(
            today,
            repository.todaySteps,
            heartSeries.map { it.count }.distinctUntilChanged(),
            ticker(STATS_REFRESH_MS)
        ) { date, _, _, _ -> date }
            .mapLatest { repository.getTodayStats(it) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, WhileUiSubscribed, null)

    private val summaries = repository.getDailySummaries(SUMMARY_DAYS)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList<DailySummaryEntity>())

    /** Today's row from daily_summary: active minutes and resting heart rate. */
    val todaySummary: StateFlow<DailySummaryEntity?> = today
        .flatMapLatest { repository.observeDailySummary(it) }
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    val streak: StateFlow<Int> = combine(summaries, todayStats, settings.stepGoal, today) { list, stats, goal, date ->
        val byDate = HashMap<LocalDate, Int>(list.size * 2)
        list.forEach { s -> runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { byDate[it] = s.totalSteps } }
        byDate[date] = maxOf(byDate[date] ?: 0, stats?.totalSteps ?: 0)
        goalStreak(byDate, goal, date)
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, 0)

    val todayWorkouts: StateFlow<List<WorkoutEntity>> = today
        .flatMapLatest { repository.observeWorkoutsBetween(it.startMillis(), it.endMillis()) }
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    fun startScan() = repository.startScan()
    fun stopScan() = repository.stopScan()
    fun connectSaved() = repository.connectSaved()
    fun connectToDevice(address: String, name: String?) = repository.connectToDevice(address, name)
    fun forgetDevice() = repository.forgetDevice()
    fun disconnect() = repository.disconnect()
    fun syncAllData() = repository.syncAllData()
    fun syncTime() = repository.syncTime()

    private companion object {
        const val SUMMARY_DAYS = 400
        const val READINGS_THROTTLE_MS = 1_000L
        const val STATS_REFRESH_MS = 60_000L
    }
}
