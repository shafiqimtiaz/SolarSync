package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.domain.StatsRange
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.startMillis
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import javax.inject.Inject

/** Everything the Heart screen needs; the screen works the numbers out with HealthMath. */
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
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val today = LocalDate.now()
    private val range = MutableStateFlow(StatsRange.DAY)
    private val day = MutableStateFlow(today)

    private val dayReadings = day.flatMapLatest { repository.getHeartRateRange(it.startMillis(), it.endMillis()) }

    val state: StateFlow<HeartUiState> = combine(
        range, day, dayReadings, repository.getDailySummaries(SUMMARY_DAYS), settings.age
    ) { r, d, readings, summaries, age ->
        HeartUiState(r, d, today, readings.sortedBy { it.timestamp }, summaries, age)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000),
        HeartUiState(StatsRange.DAY, today, today, emptyList(), emptyList(), settings.age.value)
    )

    fun setRange(value: StatsRange) { range.value = value }
    fun setDay(value: LocalDate) { day.value = value }
    fun syncHeartRate() = repository.syncHeartRate()

    private companion object {
        const val SUMMARY_DAYS = 400
    }
}
