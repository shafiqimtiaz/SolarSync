package com.solarsync.app.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.domain.StatsRange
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
import javax.inject.Inject

/** Everything the Heart screen needs; the screen works the numbers out with HealthMath. */
@Immutable
data class HeartUiState(
    val range: StatsRange,
    val day: LocalDate,
    val today: LocalDate,
    /** Readings of [day], oldest first. */
    val dayReadings: List<HeartRateEntity>,
    val summaries: List<DailySummaryEntity>,
    val age: Int
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HeartRateViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val savedHandle = savedState
    private val today = todayFlow().stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    // Kept in the SavedStateHandle so the tab survives rotation and process death. A null day means "today".
    private val range = savedState.getStateFlow(KEY_RANGE, StatsRange.DAY.name).map { StatsRange.fromName(it) }
    private val selectedDay = savedState.getStateFlow<String?>(KEY_DAY, null)

    private val day = combine(selectedDay, today) { saved, now ->
        val parsed = saved?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (parsed == null || parsed.isAfter(now)) now else parsed
    }.distinctUntilChanged()

    private val dayReadings = day
        .flatMapLatest { repository.getHeartRateRange(it.startMillis(), it.endMillis()) }
        .throttleLatest(READINGS_THROTTLE_MS)

    val state: StateFlow<HeartUiState> = combine(
        range, day, today, dayReadings, repository.getDailySummaries(SUMMARY_DAYS), settings.age
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HeartUiState(
            range = values[0] as StatsRange, day = values[1] as LocalDate, today = values[2] as LocalDate,
            dayReadings = values[3] as List<HeartRateEntity>, summaries = values[4] as List<DailySummaryEntity>,
            age = values[5] as Int
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope, WhileUiSubscribed,
            HeartUiState(StatsRange.DAY, LocalDate.now(), LocalDate.now(), emptyList(), emptyList(), settings.age.value)
        )

    fun setRange(value: StatsRange) { savedHandle[KEY_RANGE] = value.name }
    fun setDay(value: LocalDate) { savedHandle[KEY_DAY] = if (value >= today.value) null else value.toString() }
    fun syncHeartRate() = repository.syncHeartRate()
    val isSyncing: StateFlow<Boolean> = repository.isSyncing
    val canSync: StateFlow<Boolean> = repository.connectionState
        .map { it is com.solarsync.app.ble.HaylouConnectionManager.ConnectionState.Connected }
        .stateIn(viewModelScope, WhileUiSubscribed, false)

    private companion object {
        const val SUMMARY_DAYS = 400
        const val READINGS_THROTTLE_MS = 500L
        const val KEY_RANGE = "range"
        const val KEY_DAY = "day"
    }
}
