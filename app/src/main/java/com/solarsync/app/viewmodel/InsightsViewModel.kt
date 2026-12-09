package com.solarsync.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.domain.HrZone
import com.solarsync.app.domain.WeekInsight
import com.solarsync.app.domain.caloriesKcal
import com.solarsync.app.domain.distanceText
import com.solarsync.app.domain.endMillis
import com.solarsync.app.domain.maxHeartRate
import com.solarsync.app.domain.startMillis
import com.solarsync.app.domain.todayFlow
import com.solarsync.app.domain.weekInsight
import com.solarsync.app.domain.zoneMinutes
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** Numbers for the Insights screen: one week of steps, heart rate and goals. */
data class InsightsUiState(
    val hasData: Boolean = false,
    val week: WeekInsight? = null,
    val distance: String = "0.0",
    val distanceUnit: String = "km",
    val calories: Int = 0,
    val maxHr: Int = 0,
    val zones: Map<HrZone, Int> = emptyMap(),
    val hasZoneHistory: Boolean = false,
    val allTimeSteps: Int = 0,
    val daysTracked: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val repository: SensorRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val summaries = repository.getDailySummaries(SUMMARY_DAYS)

    private val today = todayFlow().stateIn(viewModelScope, WhileUiSubscribed, LocalDate.now())

    private val weekReadings = today
        .flatMapLatest { date -> repository.getHeartRateRange(date.minusDays(6).startMillis(), date.endMillis()) }
        .flowOn(Dispatchers.Default)

    private val profile = combine(
        settings.heightCm,
        settings.weightKg,
        settings.metric,
        settings.age
    ) { height, weight, metric, age -> Profile(height, weight, metric, age) }

    val state: StateFlow<InsightsUiState> = combine(
        summaries,
        today,
        settings.stepGoal,
        profile,
        weekReadings
    ) { summaries, date, goal, profile, readings -> Params(summaries, date, goal, profile, readings) }
        .mapLatest { p ->
            val insight = weekInsight(p.summaries, p.today, p.goal)
            val all = repository.getAllTimeStats()
            val maxHr = maxHeartRate(p.profile.age)
            InsightsUiState(
                hasData = insight.daysWithData > 0,
                week = insight,
                distance = distanceText(insight.steps, p.profile.heightCm, p.profile.metric).first,
                distanceUnit = distanceText(insight.steps, p.profile.heightCm, p.profile.metric).second,
                calories = caloriesKcal(insight.steps, p.profile.weightKg),
                maxHr = maxHr,
                zones = zoneMinutes(p.readings, maxHr),
                hasZoneHistory = p.readings.any { it.source != 0 },
                allTimeSteps = all.totalSteps,
                daysTracked = all.daysTracked
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, WhileUiSubscribed, InsightsUiState())

    private data class Profile(val heightCm: Int, val weightKg: Int, val metric: Boolean, val age: Int)

    private data class Params(
        val summaries: List<com.solarsync.app.data.entity.DailySummaryEntity>,
        val today: LocalDate,
        val goal: Int,
        val profile: Profile,
        val readings: List<com.solarsync.app.data.entity.HeartRateEntity>
    )

    private companion object {
        const val SUMMARY_DAYS = 90
    }
}
