package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.domain.SleepDecoder
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.autoSleepTags
import com.solarsync.app.domain.stepsByDate
import java.time.LocalDate
import com.solarsync.app.repository.SensorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class SleepViewModel @Inject constructor(
    private val repository: SensorRepository,
    private val settings: com.solarsync.app.settings.SettingsRepository
) : ViewModel() {

    val sleepGoalMin: StateFlow<Int> = settings.sleepGoalMin

    val tags: StateFlow<Map<java.time.LocalDate, Set<String>>> = settings.sleepTags

    fun toggleTag(date: java.time.LocalDate, tag: String) = settings.toggleSleepTag(date, tag)

    /** Nights decoded from the last 30 days of frames, oldest first. */
    val nights: StateFlow<List<SleepNight>> = repository.sleepFramesSince(System.currentTimeMillis() - DECODE_WINDOW_MS)
        .map { SleepDecoder.decodeNights(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    /** Manual tags plus the ones the data sets by itself (see [autoSleepTags]). */
    val allTags: StateFlow<Map<LocalDate, Set<String>>> = combine(
        nights,
        repository.getDailySummaries(DECODE_DAYS + 1),
        settings.stepGoal,
        repository.observeWorkouts(),
        settings.sleepTags
    ) { n, summaries, goal, workouts, manual ->
        val auto = autoSleepTags(n, stepsByDate(summaries, LocalDate.now(), 0), goal, workouts.map { it.startTime })
        (manual.keys + auto.keys).associateWith { manual[it].orEmpty() + auto[it].orEmpty() }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, emptyMap())

    val canSync: StateFlow<Boolean> =
        combine(repository.connectionState, repository.watchModel) { state, model ->
            state is ConnectionState.Connected && model == WatchModel.LS05_1
        }.stateIn(viewModelScope, WhileUiSubscribed, false)

    val isSyncing: StateFlow<Boolean> = repository.isSyncing

    fun sync() = repository.syncAllData()

    private companion object {
        const val DECODE_DAYS = 30
        const val DECODE_WINDOW_MS = DECODE_DAYS * DAY_MS
    }
}
