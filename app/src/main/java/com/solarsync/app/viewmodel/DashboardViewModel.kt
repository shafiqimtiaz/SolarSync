package com.solarsync.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.goalStreak
import com.solarsync.app.domain.sleepStreak
import com.solarsync.app.domain.stepsByDate
import com.solarsync.app.domain.toLocalDateOrNull
import com.solarsync.app.health.ConnectionHealthMonitor
import com.solarsync.app.health.needsHealthBanner
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import com.solarsync.app.domain.Wellbeing
import com.solarsync.app.domain.wellbeing
import kotlin.math.roundToInt
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: SensorRepository,
    private val settings: SettingsRepository,
    private val health: ConnectionHealthMonitor,
    private val state: SavedStateHandle
) : ViewModel() {

    val connectionState = repository.connectionState
    val batteryLevel = repository.batteryLevel
    val isSyncing = repository.isSyncing
    val discoveredDevices = repository.discoveredDevices
    val savedDevice = repository.savedDevice
    val lastSyncMs = repository.lastSyncMs

    /** Decoded nights of the last 30 days, oldest first. */
    val nights: StateFlow<List<SleepNight>> = repository
        .sleepFramesSince(System.currentTimeMillis() - 30 * DAY_MS)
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

    private val _goalCelebratedOn = MutableStateFlow(settings.lastFired(GOAL_CELEBRATED))
    /** The last day the step goal got its one-time celebration. */
    val goalCelebratedOn: StateFlow<String?> = _goalCelebratedOn.asStateFlow()

    fun markGoalCelebrated(day: LocalDate) {
        settings.markFired(GOAL_CELEBRATED, day.toString())
        _goalCelebratedOn.value = day.toString()
    }
    val sleepGoalMin = settings.sleepGoalMin
    val heightCm = settings.heightCm
    val weightKg = settings.weightKg
    val metric = settings.metric
    val alarms = settings.alarms
    val syncIntervalMin = settings.syncIntervalMin

    /** Today's date; changes at midnight while the app is open. */
    val today: StateFlow<LocalDate> = todayFlow()
        .stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    /**
     * The day picked on Today, kept in the saved state so other tabs (the Trends calendar) can open a day here.
     * Null means today, so the screen follows midnight.
     */
    private val pickedDate: Flow<LocalDate?> = state.getStateFlow<String?>(PICKED_DATE, null)
        .map { s -> s?.toLocalDateOrNull() }

    /** The day the screen shows. */
    val selectedDate: StateFlow<LocalDate> = combine(today, pickedDate) { t, p -> if (p == null || p.isAfter(t)) t else p }
        .stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    fun selectDate(date: LocalDate) { state[PICKED_DATE] = if (date == today.value) null else date.toString() }

    /** The selected day's heart readings, oldest first. */
    val dayHeart: StateFlow<List<HeartRateEntity>> = selectedDate
        .flatMapLatest { repository.getHeartRateRange(it.startMillis(), it.endMillis()) }
        .throttleLatest(READINGS_THROTTLE_MS)
        .map { list -> list.sortedBy { it.timestamp } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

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

    /** The selected day's row from daily_summary: active minutes and resting heart rate. */
    val todaySummary: StateFlow<DailySummaryEntity?> = selectedDate
        .flatMapLatest { repository.observeDailySummary(it) }
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    /** The days on Today's strip (today and the five before) that have any steps or heart readings. */
    val daysWithData: StateFlow<Set<LocalDate>> = today
        .flatMapLatest { t ->
            val from = t.minusDays(DAY_STRIP_DAYS - 1L).startMillis()
            combine(repository.getStepRange(from, t.endMillis()), repository.getHeartRateRange(from, t.endMillis())) { steps, heart ->
                val zone = java.time.ZoneId.systemDefault()
                (steps.filter { it.steps > 0 }.map { it.timestamp } + heart.map { it.timestamp })
                    .mapTo(HashSet()) { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptySet())

    val todayWorkouts: StateFlow<List<WorkoutEntity>> = selectedDate
        .flatMapLatest { repository.observeWorkoutsBetween(it.startMillis(), it.endMillis()) }
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** Well-being of the last 7 days up to today, oldest first, without the days that have no data; null until read. */
    val wellbeing: StateFlow<List<Pair<LocalDate, Wellbeing>>?> = combine(
        combine(repository.getDailySummaries(WELLBEING_DAYS), repository.todaySteps, today) { s, live, t -> Triple(s, live, t) },
        nights,
        stepGoal,
        settings.sleepGoalMin
    ) { (summaries, live, t), n, goal, sleepGoal ->
        val steps = stepsByDate(summaries, t, live)
        val resting = summaries.mapNotNull { s -> s.date.toLocalDateOrNull()?.let { it to s.restingHeartRate } }.toMap()
        fun on(day: LocalDate, stepGoal: Int) = wellbeing(day, n, steps, resting, sleepGoal, stepGoal)
        // shortcut: today's steps are paced against the share of the day gone, as if steps came evenly; good enough for a running score.
        val dayShare = (java.time.LocalTime.now().toSecondOfDay() / 86_400f).coerceAtLeast(0.1f)
        val pacedGoal = (goal * dayShare).roundToInt().coerceAtLeast(1)
        (6L downTo 0L).mapNotNull { ago ->
            val day = t.minusDays(ago)
            on(day, if (ago == 0L) pacedGoal else goal)?.let { day to it }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, null)

    /** Days in a row at the step goal, counting today once it is met. */
    val stepStreak: StateFlow<Int> =
        combine(repository.getDailySummaries(STREAK_DAYS), repository.todaySteps, stepGoal, today) { summaries, live, goal, t ->
            goalStreak(stepsByDate(summaries, t, live), goal, t)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, WhileUiSubscribed, 0)

    /** Nights in a row at the sleep goal. */
    val sleepStreak: StateFlow<Int> = combine(nights, today, settings.sleepGoalMin) { n, t, g -> sleepStreak(n, g, t) }
        .stateIn(viewModelScope, WhileUiSubscribed, 0)

    fun startScan() = repository.startScan()
    fun stopScan() = repository.stopScan()
    fun connectSaved() = repository.connectSaved()
    fun connectToDevice(address: String, name: String?) = repository.connectToDevice(address, name)
    fun forgetDevice() = repository.forgetDevice()
    fun disconnect() = repository.disconnect()
    fun syncAllData() = repository.syncAllData()
    fun syncTime() = repository.syncTime()

    companion object {
        /** Saved-state key for the picked day (yyyy-MM-dd). */
        const val PICKED_DATE = "picked_date"
        private const val WELLBEING_DAYS = 22
        private const val GOAL_CELEBRATED = "goal_celebrated"

        private const val READINGS_THROTTLE_MS = 1_000L
        private const val STATS_REFRESH_MS = 60_000L
        private const val DAY_STRIP_DAYS = 6
        private const val STREAK_DAYS = 60
    }
}
