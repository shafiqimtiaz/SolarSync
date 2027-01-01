package com.solarsync.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.DirectionsWalk
import com.solarsync.app.ui.components.MetricTile
import com.solarsync.app.ui.components.Gauge
import com.solarsync.app.ui.components.SpotType
import com.solarsync.app.ui.components.ThinBars
import com.solarsync.app.ui.components.StatusBanner
import com.solarsync.app.ui.components.SettingsCard
import com.solarsync.app.ui.components.SettingsDivider
import com.solarsync.app.ui.components.ActionRow
import com.solarsync.app.ui.components.SwitchRow
import com.solarsync.app.ui.components.StepperRow
import com.solarsync.app.ui.components.ChoiceRow
import com.solarsync.app.ui.components.InfoRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.FaceFile
import com.solarsync.app.ble.GattCharInfo
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.LogEntry
import com.solarsync.app.ble.SavedDevice
import com.solarsync.app.ble.SensorData
import com.solarsync.app.ble.WatchFaceUploadState
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.domain.MAPS_PACKAGE
import com.solarsync.app.domain.MapsStatus
import com.solarsync.app.domain.RuleActionKind
import com.solarsync.app.domain.RuleConditionKind
import com.solarsync.app.domain.SleepDecoder
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.domain.SleepStageSpan
import com.solarsync.app.domain.StatsRange
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.ui.components.MapRoute
import com.solarsync.app.domain.caloriesKcal
import com.solarsync.app.domain.distanceText
import com.solarsync.app.domain.maxHeartRate
import com.solarsync.app.domain.weekInsight
import com.solarsync.app.domain.workoutStats
import com.solarsync.app.domain.zoneMinutes
import com.solarsync.app.viewmodel.InsightsUiState
import com.solarsync.app.viewmodel.AlarmsUiState
import com.solarsync.app.viewmodel.WatchUiState
import com.solarsync.app.settings.AppEntry
import com.solarsync.app.health.AutostartHelp
import com.solarsync.app.health.HealthId
import com.solarsync.app.health.HealthItem
import com.solarsync.app.health.HealthStatus
import com.solarsync.app.ble.AckState
import com.solarsync.app.ble.Gender
import com.solarsync.app.ble.WatchSetting
import com.solarsync.app.viewmodel.HeartUiState
import com.solarsync.app.viewmodel.StepsUiState
import java.time.YearMonth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.solarsync.app.repository.SensorRepository.AllTimeStats
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.Routes
import com.solarsync.app.ui.SolarBottomBar
import com.solarsync.app.ui.screens.*
import com.solarsync.app.ui.theme.Accent
import com.solarsync.app.ui.theme.ThemeMode
import com.solarsync.app.ui.theme.SolarSyncTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.math.sin
import kotlin.random.Random

/**
 * Golden screenshots, committed in app/src/test/screenshots. `./gradlew recordRoborazziDebug` rewrites them
 * after an intended UI change; `./gradlew verifyRoborazziDebug` fails when a screen no longer matches.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 9)
    private val zone = ZoneId.systemDefault()

    private fun millis(hour: Int, minute: Int = 0): Long =
        today.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun fakeHeartRates(): List<HeartRateEntity> {
        val random = Random(7)
        return (0 until 72).map { i ->
            val minutes = 7 * 60 + i * 10
            val base = 66 + 10 * sin(i / 9.0) + if (i in 30..40) 62 else 0
            HeartRateEntity(
                timestamp = millis(minutes / 60, minutes % 60),
                bpm = (base + random.nextInt(-3, 4)).toInt().coerceIn(54, 150),
                source = 1
            )
        }
    }

    private fun fakeSteps(): List<StepEntity> {
        val perHour = listOf(120, 380, 910, 640, 310, 220, 760, 540, 430, 180, 620, 310)
        return perHour.mapIndexed { i, steps ->
            val hour = 7 + i
            StepEntity(
                timestamp = millis(hour),
                steps = steps,
                runSteps = if (steps > 600) steps / 5 else 0,
                walkSteps = steps - if (steps > 600) steps / 5 else 0,
                year = today.year, month = today.monthValue, day = today.dayOfMonth,
                hour = hour, minute = 0
            )
        }
    }

    /** Last night: 23:40 to 06:52, cycling through light, deep and REM with a short wake. */
    private fun fakeNight(): SleepNight {
        val start = today.minusDays(1).atTime(23, 40).atZone(zone).toInstant().toEpochMilli()
        val plan = listOf(
            SleepStage.LIGHT to 35, SleepStage.DEEP to 60, SleepStage.LIGHT to 40, SleepStage.REM to 25,
            SleepStage.AWAKE to 8, SleepStage.LIGHT to 70, SleepStage.DEEP to 45, SleepStage.REM to 35,
            SleepStage.LIGHT to 50, SleepStage.REM to 24
        )
        var t = start
        val spans = plan.map { (stage, min) -> SleepStageSpan(t, t + min * 60_000L, stage).also { t += min * 60_000L } }
        return SleepDecoder.groupNights(spans, zone).single()
    }

    /** 28 days of hourly steps: commute peaks on weekdays, a long late-morning walk at weekends. */
    private fun fakeHourlyMonth(): List<StepEntity> = (1..28).flatMap { ago ->
        val date = today.minusDays(ago.toLong())
        val weekend = date.dayOfWeek.value >= 6
        (6..22).map { hour ->
            val steps = when {
                weekend && hour in 10..12 -> 1400 + ago * 13 % 300
                !weekend && (hour == 8 || hour == 18) -> 1100 + ago * 17 % 250
                !weekend && hour == 13 -> 700
                hour in 9..17 -> 160 + (hour * ago) % 120
                else -> 60 + (hour * 7 + ago) % 90
            }
            StepEntity(
                timestamp = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
                steps = steps, runSteps = 0, walkSteps = steps,
                year = date.year, month = date.monthValue, day = date.dayOfMonth, hour = hour, minute = 0
            )
        }
    }

    private fun fakeBatteryDays(): List<com.solarsync.app.domain.BatteryDay> =
        (13 downTo 0).map { ago ->
            com.solarsync.app.domain.BatteryDay(today.minusDays(ago.toLong()), gained = listOf(4, 9, 2, 0, 6, 11, 7)[ago % 7], used = 7 + ago % 3)
        }

    private fun fakeBattery(): List<BatteryEntity> =
        (0..10).map { BatteryEntity(millis(7 + it, 15), 96 - it * 1 - if (it > 6) 1 else 0) }

    private val stepPattern = listOf(
        6420, 8210, 9540, 5120, 7380, 10320, 4210, 6890, 8750, 7020, 11200, 5630, 8020, 9100, 6240, 7740,
        8300, 9900, 4800, 7100, 8600, 10100, 6500, 5900, 8800, 9300, 7200, 6100, 8400, 9700
    )

    /** 45 days ending today, newest first, like the repository returns them. */
    private fun fakeSummaries(): List<DailySummaryEntity> =
        (0 until 45).map { i ->
            val s = stepPattern[i % stepPattern.size] + if (i >= 30) 300 else 0
            DailySummaryEntity(
                date = today.minusDays(i.toLong()).toString(),
                totalSteps = s,
                avgHeartRate = 68f + (i * 7 % 9),
                maxHeartRate = 120 + i % 9,
                minHeartRate = 52 + i % 5,
                activeMinutes = s / 110,
                lastUpdated = 0L,
                restingHeartRate = if (i == 20) 0 else 55 + (i * 3 % 7) + if (i < 7) 0 else 2
            )
        }

    private fun fakeWorkouts(): List<WorkoutSummary> {
        val now = millis(15, 0)
        val rates = fakeHeartRates() + (0 until 12).map {
            HeartRateEntity(millis(17, 30) + it * 3 * 60_000L, 124 + it * 3 + (it % 3) * 4, 0)
        }
        val items = listOf(
            WorkoutEntity(3, millis(7, 40), millis(8, 22), 1, "Outdoor run"),
            WorkoutEntity(2, today.minusDays(1).atTime(18, 5).atZone(zone).toInstant().toEpochMilli(), today.minusDays(1).atTime(18, 50).atZone(zone).toInstant().toEpochMilli(), 0x81, "Walk"),
            WorkoutEntity(1, today.minusDays(3).atTime(17, 30).atZone(zone).toInstant().toEpochMilli(), today.minusDays(3).atTime(18, 6).atZone(zone).toInstant().toEpochMilli(), 2, "Biking")
        )
        return items.map { w ->
            val hr = (0..(((w.endTime!! - w.startTime) / 60_000L) / 3).toInt()).map {
                HeartRateEntity(w.startTime + it * 3 * 60_000L, 118 + (it * 7) % 38 + it, 0)
            }
            val steps = (0 until ((w.endTime!! - w.startTime) / 60_000L).toInt()).map {
                com.solarsync.app.data.entity.MinuteStepEntity(w.startTime + it * 60_000L, if (w.sportKind == 2) 0 else 96 + it % 9)
            }
            WorkoutSummary(w, workoutStats(w, hr, steps, now), hr)
        }
    }

    private fun heartState(range: StatsRange, day: LocalDate = today, summaries: List<DailySummaryEntity> = fakeSummaries()) = HeartUiState(
        range = range, day = day, today = today,
        dayReadings = fakeHeartRates(), summaries = summaries, age = 30
    )

    private fun stepsState(range: StatsRange) = StepsUiState(
        range = range, today = today, hourly = fakeSteps(), todayTotal = 6420,
        summaries = fakeSummaries(), goal = 8000, heightCm = 172, weightKg = 68, metric = true
    )

    private val alarmSlots = listOf(
        AlarmSlot(1, 0x7F, 7, 30, true),
        AlarmSlot(2, 0x15, 18, 0, true),
        AlarmSlot(3, 0, 6, 0, false)
    )

    private val stats = TodayStats(
        totalSteps = 6420, avgHeartRate = 72f, maxHeartRate = 150, minHeartRate = 54,
        runSteps = 980, walkSteps = 5440
    )

    private fun capture(
        name: String,
        fontScale: Float = 1f,
        themeMode: ThemeMode = ThemeMode.DARK,
        accent: Accent = Accent.SUN,
        content: @Composable ColumnScope.() -> Unit
    ) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                SolarSyncTheme(themeMode = themeMode, accent = accent) {
                    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Composable
    private fun ColumnScope.Framed(route: String, body: @Composable () -> Unit) {
        Box(modifier = Modifier.weight(1f)) { body() }
        SolarBottomBar(selectedTab = owningTab(route), onTabClick = {})
    }

    private fun owningTab(route: String): String = when (route) {
        Routes.HEART_RATE, Routes.STEPS, Routes.SLEEP, Routes.WORKOUTS -> Routes.HEALTH
        Routes.ALARMS, Routes.BATTERY -> Routes.WATCH
        else -> route
    }

    @Composable
    private fun Dashboard(
        hour: Int,
        state: ConnectionState = ConnectionState.Connected,
        withData: Boolean = true,
        battery: Int? = 84,
        saved: Boolean = true,
        workouts: List<WorkoutEntity> = emptyList(),
        healthBanner: Boolean = false,
        alarms: List<AlarmSlot> = emptyList(),
        todayStats: TodayStats = stats,
        active: Int = 24
    ) {
        DashboardContent(
            connectionState = state,
            deviceLabel = "Haylou Solar LS05",
            hasSavedDevice = saved,
            batteryLevel = battery,
            isSyncing = false,
            stats = if (withData) todayStats else TodayStats(0, 0f, 0, 0, 0, 0),
            activeMinutes = if (withData) active else 0,
            workouts = workouts,
            lastSyncMs = millis(hour, 0) - 4 * 60_000L,
            nowProvider = { millis(hour, 0) },
            heightCm = 172, weightKg = 68,
            heart = if (withData) fakeHeartRates().filter { it.timestamp <= millis(hour, 0) } else emptyList(),
            night = if (withData) fakeNight() else null,
            onConnectClick = {}, onDisconnectClick = {}, onForgetClick = {}, onSyncClick = {},
            onNavigateToHeartRate = {}, onNavigateToSteps = {}, onNavigateToWorkouts = {}, onNavigateToSettings = {}, onNavigateToDebug = {},
            hour = hour,
            today = today,
            daysWithData = if (withData) setOf(0L, 1L, 3L, 4L).map { today.minusDays(it) }.toSet() else emptySet(),
            showHealthBanner = healthBanner,
            alarms = alarms,
            stepStreak = if (withData) 5 else 0,
            sleepStreak = if (withData) 1 else 0
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardMorning() = capture("dashboard_morning") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 8) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1060dp-xxhdpi")
    fun dashboardNextAlarm() = capture("dashboard_next_alarm") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 8, alarms = alarmSlots) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1090dp-xxhdpi")
    fun dashboardHealthBanner() = capture("dashboard_health_banner") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 8, healthBanner = true) }
    }

    @Composable
    private fun Connection() {
        val items = listOf(
            HealthItem(HealthId.COMPANION, HealthStatus.OFF),
            HealthItem(HealthId.BOND, HealthStatus.ON),
            HealthItem(HealthId.OTHER_APPS, HealthStatus.OFF),
            HealthItem(HealthId.BATTERY, HealthStatus.OFF),
            HealthItem(HealthId.AUTOSTART, HealthStatus.CHECK_MANUALLY),
            HealthItem(HealthId.EXACT_ALARMS, HealthStatus.ON),
            HealthItem(HealthId.NEARBY, HealthStatus.ON),
            HealthItem(HealthId.NOTIFICATIONS, HealthStatus.ON),
            HealthItem(HealthId.NOTIFICATION_ACCESS, HealthStatus.NOT_NEEDED)
        )
        ConnectionHealthContent(
            items = items, brand = AutostartHelp.forManufacturer("samsung"),
            onFix = {}, onMoreHelp = {}, onBack = {}, watchName = "Haylou Solar"
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun connectionHealth() = capture("connection_health") { Connection() }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun connectionHealthLight() = capture("connection_health_light", themeMode = ThemeMode.LIGHT) { Connection() }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardAfternoon() = capture("dashboard_afternoon") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 14, workouts = fakeWorkouts().take(1).map { it.workout }) }
    }

    /** Largest common system font size: nothing may clip or overlap, and values must still be readable. */
    @Test
    @Config(qualifiers = "w411dp-h1340dp-xxhdpi")
    fun dashboardFontScale15() = capture("dashboard_font_1_5", fontScale = 1.5f) {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 8, workouts = fakeWorkouts().take(1).map { it.workout }) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardDusk() = capture("dashboard_dusk") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 18) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardNight() = capture("dashboard_night") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 22) }
    }

    @Test
    fun dashboardEmptyDisconnected() = capture("dashboard_empty_disconnected") {
        Framed(Routes.DASHBOARD) {
            Dashboard(hour = 9, state = ConnectionState.Disconnected, withData = false, battery = null, saved = false)
        }
    }

    @Test
    fun dashboardEmptyLight() = capture("dashboard_empty_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.DASHBOARD) {
            Dashboard(hour = 9, state = ConnectionState.Disconnected, withData = false, battery = null)
        }
    }

    @Test
    fun dashboardEmptyFontScale15() = capture("dashboard_empty_font_1_5", fontScale = 1.5f) {
        Framed(Routes.DASHBOARD) {
            Dashboard(hour = 9, state = ConnectionState.Disconnected, withData = false, battery = null, saved = false)
        }
    }

    @Test
    fun dashboardReconnectingWithData() = capture("dashboard_reconnecting") {
        Framed(Routes.DASHBOARD) {
            Dashboard(hour = 15, state = ConnectionState.Reconnecting(2), battery = 14)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1220dp-xxhdpi")
    fun heartRate() = capture("heart_rate") {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun heartWeek() = capture("heart_week") {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.WEEK), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun heartMonth() = capture("heart_month") {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.MONTH), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    fun heartZones() = capture("heart_zones") {
        // Scroll past the chart so the zones and resting cards fill the frame.
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {},
                listState = rememberLazyListState(3))
        }
    }

    @Test
    fun heartUnusualResting() = capture("heart_resting_note") {
        val odd = fakeSummaries().map { if (it.date == today.toString()) it.copy(restingHeartRate = 38) else it }
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY, summaries = odd), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {},
                listState = rememberLazyListState(4))
        }
    }

    @Test
    fun heartRateEmpty() = capture("heart_rate_empty") {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(
                heartState(StatsRange.DAY).copy(dayReadings = emptyList(), summaries = emptyList()),
                onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {}
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1380dp-xxhdpi")
    fun heartFontScale15() = capture("heart_font_1_5", fontScale = 1.5f) {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun heartWeekLight() = capture("heart_week_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.WEEK), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    fun heartEmptyLight() = capture("heart_empty_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY).copy(dayReadings = emptyList(), summaries = emptyList()), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    /** Late morning with almost no steps and no hourly rows yet, as on a real first day. */
    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardQuietMorning() = capture("dashboard_quiet_morning") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 11, todayStats = TodayStats(21, 87f, 99, 57, 0, 0), active = 0) }
    }

    @Test
    fun stepsWithoutHourlyRows() = capture("steps_no_hourly") {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY).copy(hourly = emptyList(), todayTotal = 21), onRangeChange = {}, onBack = {}, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h950dp-xxhdpi")
    fun steps() = capture("steps") {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1020dp-xxhdpi")
    fun stepsFontScale15() = capture("steps_font_1_5", fontScale = 1.5f) {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h950dp-xxhdpi")
    fun stepsLight() = capture("steps_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    @Test
    fun stepsEmpty() = capture("steps_empty") {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY).copy(hourly = emptyList(), todayTotal = 0, summaries = emptyList()), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    @Test
    fun stepsEmptyLight() = capture("steps_empty_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY).copy(hourly = emptyList(), todayTotal = 0, summaries = emptyList()), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun stepsWeek() = capture("steps_week") {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.WEEK), onRangeChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun stepsMonth() = capture("steps_month") {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.MONTH), onRangeChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1080dp-xxhdpi")
    fun workouts() = capture("workouts") {
        Framed(Routes.WORKOUTS) {
            WorkoutsContent(
                workouts = fakeWorkouts(), onBack = {}, today = today, onStartLive = {},
                walks = listOf(com.solarsync.app.domain.WalkCandidate(millis(17, 0), 2640))
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun workoutsLiveLight() = capture("workouts_live_light", themeMode = ThemeMode.LIGHT, accent = Accent.MINT) {
        val start = millis(14, 0)
        val live = WorkoutSummary(WorkoutEntity(9, start, null, 1, "Outdoor workout"), workoutStats(WorkoutEntity(9, start, null, 1, "Outdoor workout"), emptyList(), emptyList(), millis(14, 23)), emptyList())
        Framed(Routes.WORKOUTS) {
            WorkoutsContent(
                workouts = listOf(live) + fakeWorkouts(), onBack = {}, today = today,
                activeStartMs = start, activeDistanceMeters = 3840.0, activeHeartRate = 142,
                onStartLive = {}, onStopLive = {}, clock = { millis(14, 23) + 17_000L }
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    fun workoutsLight() = capture("workouts_light", themeMode = ThemeMode.LIGHT) {
        val kinds = listOf(0x08 to "Climbing", 0x0A to "Basketball", 0x0B to "Football", 0x12 to "Spinning", 0x13 to "Yoga", 0x16 to "Gymnastics", 0x17 to "Rowing", 0x19 to "Integrated training")
        val run = fakeWorkouts().first()
        Framed(Routes.WORKOUTS) {
            WorkoutsContent(
                workouts = kinds.mapIndexed { i, (kind, name) -> run.copy(workout = run.workout.copy(id = i.toLong(), sportKind = kind, sportName = name)) },
                onBack = {}, today = today, onStartLive = {}, kmAlert = false,
                walks = listOf(com.solarsync.app.domain.WalkCandidate(millis(17, 0), 2640))
            )
        }
    }

    @Test
    fun workoutsEmpty() = capture("workouts_empty") {
        Framed(Routes.WORKOUTS) { WorkoutsContent(workouts = emptyList(), onBack = {}, today = today, onStartLive = {}) }
    }

    @Test
    fun workoutsEmptyLight() = capture("workouts_empty_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.WORKOUTS) {
            WorkoutsContent(workouts = emptyList(), onBack = {}, today = today, onStartLive = {}, permissionDenied = true)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1350dp-xxhdpi")
    fun workoutsFontScale15() = capture("workouts_font_1_5", fontScale = 1.5f) {
        Framed(Routes.WORKOUTS) {
            WorkoutsContent(
                workouts = fakeWorkouts(), onBack = {}, today = today, onStartLive = {},
                walks = listOf(com.solarsync.app.domain.WalkCandidate(millis(17, 0), 2640))
            )
        }
    }

    /** A loop of about 5.4 km through a wiggly park path, one fix every 6 s, faster in the middle. */
    private fun fakeTrack(w: WorkoutEntity): List<com.solarsync.app.domain.TrackPoint> = (0..400).map { i ->
        val a = (i + 14 * sin(i / 60.0)) / 400.0 * 5.9
        val r = 0.0075 + 0.0012 * sin(a * 5) + 0.0006 * sin(a * 11)
        com.solarsync.app.domain.TrackPoint(w.startTime + i * 6_000L, 38.72 + r * sin(a), -9.14 + 1.5 * r * kotlin.math.cos(a))
    }

    /** Four loops spread over a few kilometres. */
    private val fakeRoutes by lazy {
        val loop = fakeTrack(fakeWorkouts().first().workout)
        listOf(0.0 to 0.0, 0.021 to 0.018, -0.016 to 0.027, 0.008 to -0.032).map { (north, east) ->
            MapRoute(loop.map { it.copy(lat = it.lat + north, lon = it.lon + east) })
        }
    }

    @Test
    fun map() = capture("map") { Framed(Routes.WORKOUTS) { MapContent(fakeRoutes, onBack = {}) } }

    @Test
    fun mapLightFontScale15() = capture("map_light_font_1_5", themeMode = ThemeMode.LIGHT, fontScale = 1.5f) {
        Framed(Routes.WORKOUTS) { MapContent(fakeRoutes, onBack = {}) }
    }

    @Test
    fun mapEmpty() = capture("map_empty") { Framed(Routes.WORKOUTS) { MapContent(emptyList(), onBack = {}) } }

    @Composable
    private fun Detail(summary: WorkoutSummary, track: List<com.solarsync.app.domain.TrackPoint> = emptyList()) =
        Box(modifier = Modifier.background(MaterialTheme.colorScheme.surface).padding(18.dp)) {
            WorkoutDetailContent(summary, today, track = track, onShareGpx = {}, onDelete = {}, onRename = {})
        }

    @Test
    @Config(qualifiers = "w411dp-h550dp-xxhdpi")
    fun workoutDetail() = capture("workout_detail") { Detail(fakeWorkouts().first()) }

    @Test
    @Config(qualifiers = "w411dp-h550dp-xxhdpi")
    fun workoutDetailLight() = capture("workout_detail_light", themeMode = ThemeMode.LIGHT) { Detail(fakeWorkouts().first()) }

    @Test
    @Config(qualifiers = "w411dp-h620dp-xxhdpi")
    fun workoutDetailFontScale15() = capture("workout_detail_font_1_5", fontScale = 1.5f) { Detail(fakeWorkouts().first()) }

    @Test
    @Config(qualifiers = "w411dp-h1270dp-xxhdpi")
    fun workoutDetailRoute() = capture("workout_detail_route") { fakeWorkouts().first().let { Detail(it, fakeTrack(it.workout)) } }

    @Test
    @Config(qualifiers = "w411dp-h1270dp-xxhdpi")
    fun workoutDetailRouteLight() = capture("workout_detail_route_light", themeMode = ThemeMode.LIGHT, accent = Accent.GRAPE) {
        fakeWorkouts().first().let { Detail(it, fakeTrack(it.workout)) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1570dp-xxhdpi")
    fun workoutDetailRouteFontScale15() = capture("workout_detail_route_font_1_5", fontScale = 1.5f) {
        fakeWorkouts().first().let { Detail(it, fakeTrack(it.workout)) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1080dp-xxhdpi")
    fun battery() = capture("battery") {
        Framed(Routes.BATTERY) {
            BatteryContent(
                batteryHistory = fakeBattery(),
                currentBattery = 84,
                drainRate = 1.1f,
                onBack = {},
                onSyncClick = {},
                days = fakeBatteryDays()
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1080dp-xxhdpi")
    fun batteryLight() = capture("battery_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.BATTERY) { BatteryContent(fakeBattery(), 84, 1.1f, onBack = {}, onSyncClick = {}, days = fakeBatteryDays()) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xxhdpi")
    fun batteryFontScale15() = capture("battery_font_1_5", fontScale = 1.5f) {
        Framed(Routes.BATTERY) { BatteryContent(fakeBattery(), 14, 1.1f, onBack = {}, onSyncClick = {}, days = fakeBatteryDays()) }
    }

    @Test
    fun batteryEmpty() = capture("battery_empty") {
        Framed(Routes.BATTERY) { BatteryContent(emptyList(), null, null, onBack = {}, onSyncClick = {}) }
    }

    private val watchState = WatchUiState(
        connection = ConnectionState.Connected,
        device = SavedDevice("C4:7C:8D:12:AB:34", "Haylou Solar LS05"),
        battery = 84,
        batteryAt = millis(14, 5),
        drainPerHour = 0.4f,
        timeLeft = "About 8 days left",
        gainedToday = 3,
        firmware = "RH208DV000924",
        lastSyncMs = millis(14, 2),
        watchFace = SensorData.WatchFaceInfo(plateId = 3, width = 240, height = 240, type = 1, maxSizeBytes = 1_048_576),
        alarms = alarmSlots,
        mtu = 247
    )

    private fun insightsState(): InsightsUiState {
        val summaries = fakeSummaries()
        val week = weekInsight(summaries, today, 8000)
        val maxHr = maxHeartRate(30)
        val distance = distanceText(week.steps, 172, metric = true)
        return InsightsUiState(
            hasData = true,
            week = week,
            distance = distance.first,
            distanceUnit = distance.second,
            calories = caloriesKcal(week.steps, 68),
            maxHr = maxHr,
            zones = zoneMinutes(fakeHeartRates(), maxHr),
            hasZoneHistory = true,
            allTimeSteps = 336_430,
            daysTracked = 45
        )
    }

    @Composable
    private fun Health(week: List<com.solarsync.app.domain.Wellbeing> = wellbeingWeek) = HealthContent(
        stats = stats.takeIf { week.isNotEmpty() },
        restingHeartRate = if (week.isEmpty()) 0 else 58,
        stepGoal = 8000,
        lastNightAsleepMin = if (week.isEmpty()) null else 384,
        workouts = if (week.isEmpty()) emptyList() else fakeWorkouts().take(1).map { it.workout },
        onOpenHeart = {}, onOpenSteps = {}, onOpenSleep = {}, onOpenWorkouts = {},
        wellbeing = week.mapIndexed { i, w -> today.minusDays(week.lastIndex - i.toLong()) to w },
        today = today
    )

    private val wellbeingWeek = listOf(64, 71, 58, 80, 75, 69).map { com.solarsync.app.domain.Wellbeing(it, it, it, it) } +
        com.solarsync.app.domain.Wellbeing(score = 78, sleep = 91, steps = 63, heart = 80)

    @Test
    @Config(qualifiers = "w411dp-h920dp-xxhdpi")
    fun healthTabLight() = capture("health_light", themeMode = ThemeMode.LIGHT, accent = Accent.MINT) {
        Framed(Routes.HEALTH) { Health() }
    }

    @Test
    @Config(qualifiers = "w411dp-h760dp-xxhdpi")
    fun healthTabEmpty() = capture("health_empty") { Framed(Routes.HEALTH) { Health(emptyList()) } }

    @Test
    @Config(qualifiers = "w411dp-h760dp-xxhdpi")
    fun healthTabEmptyLight() = capture("health_empty_light", themeMode = ThemeMode.LIGHT) { Framed(Routes.HEALTH) { Health(emptyList()) } }

    @Test
    @Config(qualifiers = "w411dp-h920dp-xxhdpi")
    fun healthTab() = capture("health") {
        Framed(Routes.HEALTH) { Health() }
    }

    /** All tabs at the largest common font size: every label must stay readable, none may clip. */
    @Test
    @Config(qualifiers = "w411dp-h1040dp-xxhdpi")
    fun healthTabFontScale15() = capture("health_font_1_5", fontScale = 1.5f) {
        Framed(Routes.HEALTH) { Health() }
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun watch() = capture("watch") {
        Framed(Routes.WATCH) {
            WatchContent(
                watchState.copy(
                    upload = WatchFaceUploadState.FileChosen("aurora_240.bin", 183_296),
                    chosenFace = FaceFile("aurora_240.bin", 183_296)
                ),
                onBack = null, onOpenHealth = {}, onSync = {},
                onChooseFile = {}, onSendFace = {}, onFindFaces = { _ -> }, onCancelUpload = {},
                onConnect = {}, onDisconnect = {}, onForget = {},
                nowProvider = { millis(14, 10) }
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun watchUploadDoneNotBin() = capture("watch_upload_done") {
        Framed(Routes.WATCH) {
            WatchContent(
                watchState.copy(
                    upload = WatchFaceUploadState.Done("1A 03 00"),
                    chosenFace = FaceFile("aurora_240.zip", 183_296)
                ),
                onBack = null, onOpenHealth = {}, onSync = {},
                onChooseFile = {}, onSendFace = {}, onFindFaces = { _ -> }, onCancelUpload = {},
                onConnect = {}, onDisconnect = {}, onForget = {},
                nowProvider = { millis(14, 10) }
            )
        }
    }

    @Composable
    private fun ColumnScope.Watch(state: WatchUiState) = Framed(Routes.WATCH) {
        WatchContent(
            state,
            onBack = null, onOpenHealth = {}, onSync = {},
            onChooseFile = {}, onSendFace = {}, onFindFaces = { _ -> }, onCancelUpload = {},
            onConnect = {}, onDisconnect = {}, onForget = {},
            nowProvider = { millis(14, 10) }
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun watchFontScale15() = capture("watch_font_1_5", fontScale = 1.5f) {
        Watch(watchState.copy(canFindWatch = true))
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun watchEmpty() = capture("watch_empty") { Watch(WatchUiState()) }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun watchEmptyLight() = capture("watch_empty_light", themeMode = ThemeMode.LIGHT) { Watch(WatchUiState()) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun alarms() = capture("alarms") {
        Framed(Routes.ALARMS) {
            AlarmsContent(AlarmsUiState(alarmSlots, watchReady = true), onChange = {}, onBack = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun alarmsOffline() = capture("alarms_offline") {
        Framed(Routes.ALARMS) {
            AlarmsContent(AlarmsUiState(alarmSlots, watchReady = false), onChange = {}, onBack = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun alarmsFontScale15() = capture("alarms_font_1_5", fontScale = 1.5f) {
        Framed(Routes.ALARMS) {
            AlarmsContent(AlarmsUiState(alarmSlots, watchReady = true), onChange = {}, onBack = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun alarmsLight() = capture("alarms_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.ALARMS) {
            AlarmsContent(AlarmsUiState(alarmSlots, watchReady = true), onChange = {}, onBack = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    fun settingsFontScale15() = capture("settings_font_1_5", fontScale = 1.5f) {
        SettingsContent(
            settingsState.copy(watchIsLs05 = true, watchConnected = true), object : SettingsActions {}, fakeApps, onBack = {}
        )
    }

    @Composable
    private fun Trends(
        tab: TrendsTab = TrendsTab.WEEK,
        summaries: List<DailySummaryEntity> = fakeSummaries()
    ) = TrendsContent(
        initialTab = tab,
        dailySummaries = summaries,
        allTimeStats = AllTimeStats(totalSteps = 336_430, daysTracked = 45),
        month = YearMonth.of(2026, 12),
        goal = 8000,
        onMonthChange = {}, onDayClick = {},
        onBack = null,
        today = today,
        insights = insightsState(),
        nights = sleepWeek(),
        hourly = fakeHourlyMonth()
    )

    @Test
    @Config(qualifiers = "w411dp-h1420dp-xxhdpi")
    fun trendsWeek() = capture("trends_week") { Framed(Routes.TRENDS) { Trends(TrendsTab.WEEK) } }

    @Test
    @Config(qualifiers = "w411dp-h1420dp-xxhdpi")
    fun trendsWeekLight() = capture("trends_week_light", themeMode = ThemeMode.LIGHT) { Framed(Routes.TRENDS) { Trends(TrendsTab.WEEK) } }

    @Test
    @Config(qualifiers = "w411dp-h1620dp-xxhdpi")
    fun trendsWeekFontScale15() = capture("trends_week_font_1_5", fontScale = 1.5f) { Framed(Routes.TRENDS) { Trends(TrendsTab.WEEK) } }

    @Test
    @Config(qualifiers = "w411dp-h1520dp-xxhdpi")
    fun trendsPatterns() = capture("trends_patterns") { Framed(Routes.TRENDS) { Trends(TrendsTab.PATTERNS) } }

    @Test
    @Config(qualifiers = "w411dp-h1520dp-xxhdpi")
    fun trendsPatternsLight() = capture("trends_patterns_light", themeMode = ThemeMode.LIGHT) { Framed(Routes.TRENDS) { Trends(TrendsTab.PATTERNS) } }

    @Test
    @Config(qualifiers = "w411dp-h1720dp-xxhdpi")
    fun trendsPatternsFontScale15() = capture("trends_patterns_font_1_5", fontScale = 1.5f) { Framed(Routes.TRENDS) { Trends(TrendsTab.PATTERNS) } }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun trendsAll() = capture("trends_all") { Framed(Routes.TRENDS) { Trends(TrendsTab.ALL) } }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun trendsAllLight() = capture("trends_all_light", themeMode = ThemeMode.LIGHT) { Framed(Routes.TRENDS) { Trends(TrendsTab.ALL) } }

    @Test
    @Config(qualifiers = "w411dp-h800dp-xxhdpi")
    fun trendsEmpty() = capture("trends_empty") { Framed(Routes.TRENDS) { Trends(summaries = emptyList()) } }

    @Test
    @Config(qualifiers = "w411dp-h800dp-xxhdpi")
    fun trendsEmptyLight() = capture("trends_empty_light", themeMode = ThemeMode.LIGHT) { Framed(Routes.TRENDS) { Trends(summaries = emptyList()) } }

    private val fakeApps = listOf("Calendar", "Chrome", "Gmail", "Maps", "Messages", "Phone", "Signal", "Telegram", "WhatsApp")
        .map { AppEntry("com.example.${it.lowercase()}", it) }

    private val settingsState = SettingsState(
        heightCm = 172, weightKg = 68, age = 30, gender = Gender.FEMALE, stepGoal = 8000,
        forwardNotifications = true, notificationAccess = false,
        forwardedApps = setOf("com.example.signal", "com.example.whatsapp", "com.example.gmail"),
        weatherEnabled = true, weatherCity = "Lisbon",
        weatherStatus = "Sent at 14:05: 14°, high 16°, low 9°.",
        watchName = "Haylou Solar LS05", firmware = "1.2.3", appVersion = "1.0.0"
    )

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun settingsTop() = capture("settings_top") {
        SettingsContent(
            settingsState.copy(
                watchIsLs05 = true, watchConnected = true,
                watchAcks = WatchSetting.entries.associateWith { AckState.CONFIRMED }
            ),
            object : SettingsActions {}, fakeApps, onBack = {}
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1220dp-xxhdpi")
    fun heartRateLight() = capture("heart_rate_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun stepsWeekLight() = capture("steps_week_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.WEEK), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun watchLight() = capture("watch_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.WATCH) {
            WatchContent(
                watchState.copy(canFindWatch = true),
                onBack = null, onOpenHealth = {}, onSync = {},
                onChooseFile = {}, onSendFace = {}, onFindFaces = { _ -> }, onCancelUpload = {},
                onConnect = {}, onDisconnect = {}, onForget = {},
                nowProvider = { millis(14, 10) }
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun settingsLight() = capture("settings_light", themeMode = ThemeMode.LIGHT) {
        SettingsContent(settingsState, object : SettingsActions {}, fakeApps, onBack = {})
    }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardDark() = capture("dashboard_dark", themeMode = ThemeMode.DARK) {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 14) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardLight() = capture("dashboard_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 14) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1010dp-xxhdpi")
    fun dashboardLightGrape() = capture("dashboard_light_grape", themeMode = ThemeMode.LIGHT, accent = Accent.GRAPE) {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 14) }
    }

    @Test
    @Config(qualifiers = "w411dp-h950dp-xxhdpi")
    fun stepsLightEmber() = capture("steps_light_ember", themeMode = ThemeMode.LIGHT, accent = Accent.EMBER) {
        Framed(Routes.STEPS) {
            StepsContent(stepsState(StatsRange.DAY), onRangeChange = {}, onBack = null, onSyncClick = {}, currentHour = 14)
        }
    }

    private fun sleepWeek(): List<SleepNight> {
        fun night(daysAgo: Long, bedHour: Int, minutes: Int): SleepNight {
            val start = today.minusDays(daysAgo + 1).atTime(bedHour, 10).atZone(zone).toInstant().toEpochMilli()
            return SleepDecoder.groupNights(listOf(SleepStageSpan(start, start + minutes * 60_000L, SleepStage.LIGHT)), zone).single()
        }
        return listOf(night(5, 23, 412), night(4, 23, 498), night(2, 22, 365)) + fakeNight()
    }

    @Composable
    private fun Sleep(nights: List<SleepNight>, tags: Map<LocalDate, Set<String>> = emptyMap()) =
        SleepContent(nights, tags = tags, canSync = true, isSyncing = false, onSync = {}, onBack = {}, today = today)

    @Test
    @Config(qualifiers = "w411dp-h1280dp-xxhdpi")
    fun sleepDark() = capture("sleep_dark") {
        Framed(Routes.SLEEP) {
            Sleep(sleepWeek())
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun sleepInsights() = capture("sleep_insights") {
        // A fortnight with coffee on every third night, so there is something to compare.
        val nights = (13L downTo 1L).map { ago ->
            val start = today.minusDays(ago + 1).atTime(23, 10).atZone(zone).toInstant().toEpochMilli()
            val minutes = if (ago % 3 == 0L) 370 else 440 + (ago % 4).toInt() * 8
            SleepDecoder.groupNights(listOf(SleepStageSpan(start, start + minutes * 60_000L, SleepStage.LIGHT)), zone).single()
        } + fakeNight()
        val tags = nights.associate { night ->
            val ago = today.toEpochDay() - night.date.toEpochDay()
            night.date to setOfNotNull("Late coffee".takeIf { ago % 3 == 0L }, "Workout".takeIf { ago % 4 == 1L })
        }
        Framed(Routes.SLEEP) { Sleep(nights, tags) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1280dp-xxhdpi")
    fun sleepLight() = capture("sleep_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.SLEEP) {
            Sleep(sleepWeek())
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1280dp-xxhdpi")
    fun sleepLightGrape() = capture("sleep_light_grape", themeMode = ThemeMode.LIGHT, accent = Accent.GRAPE) {
        Framed(Routes.SLEEP) {
            Sleep(sleepWeek())
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1570dp-xxhdpi")
    fun sleepFontScale15() = capture("sleep_font_1_5", fontScale = 1.5f) {
        Framed(Routes.SLEEP) {
            Sleep(sleepWeek())
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun sleepEmpty() = capture("sleep_empty") {
        Framed(Routes.SLEEP) {
            Sleep(emptyList())
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun sleepEmptyLight() = capture("sleep_empty_light", themeMode = ThemeMode.LIGHT) {
        Framed(Routes.SLEEP) {
            Sleep(emptyList())
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1220dp-xxhdpi")
    fun heartRateDark() = capture("heart_rate_dark", themeMode = ThemeMode.DARK, accent = Accent.SKY) {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(heartState(StatsRange.DAY), onRangeChange = {}, onDayChange = {}, onBack = null, onSyncClick = {})
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun settingsAppearanceDark() = capture("settings_appearance_dark", themeMode = ThemeMode.DARK, accent = Accent.BUBBLEGUM) {
        SettingsContent(
            settingsState.copy(themeMode = ThemeMode.DARK, accent = Accent.BUBBLEGUM), object : SettingsActions {}, fakeApps, onBack = {}
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun watchMint() = capture("watch_mint", accent = Accent.MINT) {
        Framed(Routes.WATCH) {
            WatchContent(
                watchState.copy(canFindWatch = true, ringing = true, battery = 14),
                onBack = null, onOpenHealth = {}, onSync = {},
                onChooseFile = {}, onSendFace = {}, onFindFaces = { _ -> }, onCancelUpload = {},
                onConnect = {}, onDisconnect = {}, onForget = {},
                nowProvider = { millis(14, 10) }
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun settingsNotifications() = capture("settings_notifications") {
        SettingsContent(
            settingsState.copy(quietHoursEnabled = true, watchIsLs05 = true, watchConnected = true),
            object : SettingsActions {}, fakeApps, onBack = {},
            initialPage = SettingsPage.QUIET
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1150dp-xxhdpi")
    fun settingsMaps() = capture("settings_maps") {
        SettingsContent(
            settingsState.copy(
                notificationAccess = true, forwardedApps = setOf(MAPS_PACKAGE),
                mapsStatus = MapsStatus("In 180 m: Left, Oak St", "title: 180 m\ntext: Oak St\narrow: Left")
            ),
            object : SettingsActions {}, fakeApps, onBack = {},
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1150dp-xxhdpi")
    fun settingsBottom() = capture("settings_bottom") {
        SettingsContent(
            settingsState, object : SettingsActions {}, fakeApps, onBack = {},
            initialPage = SettingsPage.ADVANCED
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun settingsWatch() = capture("settings_watch") {
        SettingsContent(
            settingsState.copy(
                hrHighAlert = 150, hrLowAlert = 50, lostWarning = true, sedentaryEnabled = true,
                watchIsLs05 = true, watchConnected = true,
                watchAcks = mapOf(
                    WatchSetting.PROFILE to AckState.CONFIRMED, WatchSetting.DISPLAY to AckState.CONFIRMED,
                    WatchSetting.HEART_RATE to AckState.CONFIRMED, WatchSetting.SEDENTARY to AckState.NO_REPLY,
                    WatchSetting.DND to AckState.CONFIRMED
                )
            ),
            object : SettingsActions {}, fakeApps, onBack = {},
            initialPage = SettingsPage.WATCH
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun settingsProfile() = capture("settings_profile") {
        SettingsContent(
            settingsState, object : SettingsActions {}, fakeApps, onBack = {},
            initialPage = SettingsPage.PROFILE
        )
    }

    @Composable
    private fun CameraSetup() = Box(Modifier.background(MaterialTheme.colorScheme.surface).padding(top = 24.dp)) {
        CameraShutterSetup(restricted = true, onTurnOn = {}, onAppInfo = {}, onSkip = {})
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp-xxhdpi")
    fun cameraShutterSetup() = capture("camera_shutter_setup") { CameraSetup() }

    @Test
    @Config(qualifiers = "w411dp-h500dp-xxhdpi")
    fun cameraShutterSetupLight() = capture("camera_shutter_setup_light", themeMode = ThemeMode.LIGHT) { CameraSetup() }

    @Test
    @Config(qualifiers = "w411dp-h800dp-xxhdpi")
    fun cameraShutterSetupFontScale15() = capture("camera_shutter_setup_font_1_5", fontScale = 1.5f) { CameraSetup() }

    @Test
    @Config(qualifiers = "w411dp-h700dp-xxhdpi")
    fun settingsWeather() = capture("settings_weather") {
        SettingsContent(
            settingsState, object : SettingsActions {}, fakeApps, onBack = {},
            initialPage = SettingsPage.WEATHER
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h700dp-xxhdpi")
    fun settingsHealthConnect() = capture("settings_health") {
        SettingsContent(
            settingsState.copy(
                healthConnect = com.solarsync.app.health.HealthConnectUi(enabled = true, granted = false)
            ),
            object : SettingsActions {}, fakeApps, onBack = {},
            initialPage = SettingsPage.HEALTH
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun automation() = capture("automation") { Rules() }

    @Composable
    private fun Rules() {
        AutomationContent(
            rules = listOf(
                com.solarsync.app.domain.Rule(
                    id = 1, name = "High heart rate",
                    condition = RuleConditionKind.HR_ABOVE,
                    threshold = 120, durationSec = 30,
                    action = RuleActionKind.WATCH_ALERT,
                    actionText = "Easy there", cooldownMin = 15
                ),
                com.solarsync.app.domain.Rule(
                    id = 2, name = "Desk reminder",
                    condition = RuleConditionKind.NO_STEPS,
                    threshold = 45, durationSec = 0,
                    action = RuleActionKind.RING_PHONE,
                    cooldownMin = 60
                )
            ),
            webhookUrl = "https://ntfy.sh/solarsync-demo",
            headerName = "Title",
            headerValue = "SolarSync",
            webhookStatus = "Sent (HTTP 200).",
            testing = false,
            dndAccess = true,
            macroEnabled = true,
            macroPlayPause = "WEBHOOK",
            macroNext = "CAMERA",
            macroPrevious = "NONE"
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1350dp-xxhdpi")
    fun automationTriggersLight() {
        fun rule(id: Long, name: String, on: RuleConditionKind, action: RuleActionKind, cooldown: Int = 15) =
            com.solarsync.app.domain.Rule(id, name, condition = on, threshold = 20, durationSec = 30, action = action, cooldownMin = cooldown)
        capture("automation_triggers_light", themeMode = ThemeMode.LIGHT, accent = Accent.GRAPE) {
            AutomationContent(
                rules = listOf(
                    rule(1, "Goal done", RuleConditionKind.STEP_GOAL, RuleActionKind.WATCH_ALERT),
                    rule(2, "Charge me", RuleConditionKind.BATTERY_BELOW, RuleActionKind.RING_PHONE, cooldown = 24 * 60),
                    rule(3, "Morning", RuleConditionKind.NEW_SLEEP, RuleActionKind.DND_OFF)
                ),
                webhookUrl = "", headerName = "", headerValue = "", webhookStatus = null, testing = false, dndAccess = true,
                macroEnabled = false, macroPlayPause = "NONE", macroNext = "NONE", macroPrevious = "NONE"
            )
        }
        composeRule.onNodeWithText("Webhook").performClick()
        composeRule.onNodeWithText("Show example").performClick()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/automation_example_light.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun automationLight() = capture("automation_light", themeMode = ThemeMode.LIGHT) { Rules() }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun automationEmptyLight() = capture("automation_empty_light", themeMode = ThemeMode.LIGHT) { NoRules() }

    @Composable
    private fun Editor(kind: RuleConditionKind) = androidx.compose.material3.Surface {
        RuleEditor(
            com.solarsync.app.domain.Rule(1, "My rule", condition = kind, threshold = 20, durationSec = 30, action = RuleActionKind.WATCH_ALERT, cooldownMin = 24 * 60),
            onSave = {}, onDelete = {}
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun ruleEditorBattery() = capture("rule_editor_battery") { Editor(RuleConditionKind.BATTERY_BELOW) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun ruleEditorStepGoalLight() = capture("rule_editor_step_goal_light", themeMode = ThemeMode.LIGHT) { Editor(RuleConditionKind.STEP_GOAL) }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun automationEmpty() = capture("automation_empty") { NoRules() }

    @Composable
    private fun NoRules() {
        AutomationContent(
            rules = emptyList(),
            webhookUrl = "",
            headerName = "",
            headerValue = "",
            webhookStatus = null,
            testing = false,
            dndAccess = false,
            macroEnabled = false,
            macroPlayPause = "NONE",
            macroNext = "NONE",
            macroPrevious = "NONE"
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun automationFontScale15() = capture("automation_font_1_5", fontScale = 1.5f) {
        AutomationContent(
            rules = listOf(
                com.solarsync.app.domain.Rule(
                    id = 1, name = "High heart rate during training",
                    condition = RuleConditionKind.HR_ABOVE,
                    threshold = 120, durationSec = 30,
                    action = RuleActionKind.WATCH_ALERT,
                    actionText = "Easy there", cooldownMin = 15
                )
            ),
            webhookUrl = "https://ntfy.sh/solarsync-demo",
            headerName = "Title",
            headerValue = "SolarSync",
            webhookStatus = null,
            testing = false,
            dndAccess = false,
            macroEnabled = true,
            macroPlayPause = "WEBHOOK",
            macroNext = "CAMERA",
            macroPrevious = "NONE"
        )
    }

    @Test
    fun workoutsLive() = capture("workouts_live") {
        WorkoutsContent(
            workouts = emptyList(),
            onBack = {},
            today = today,
            clock = { millis(14, 21) },
            activeStartMs = millis(14, 0),
            activeDistanceMeters = 2_340.0,
            activeHeartRate = 112,
            activeTrack = fakeTrack(fakeWorkouts().first().workout).take(170),
            onStartLive = {},
            onStopLive = {}
        )
    }

    @Test
    fun appPicker() = capture("app_picker") {
        Box(modifier = Modifier.background(androidx.compose.material3.MaterialTheme.colorScheme.surface).padding(top = 20.dp)) {
            AppPickerContent(fakeApps, settingsState.forwardedApps, onToggle = {})
        }
    }

    @Test
    fun debug() = capture("debug") {
        val char = GattCharInfo(
            serviceUuid = UUID.fromString("000055ff-0000-1000-8000-00805f9b34fb"),
            uuid = UUID.fromString("000033f1-0000-1000-8000-00805f9b34fb"),
            properties = 0x0C
        )
        val log = listOf(
            LogEntry(1, millis(9, 41), LogEntry.Direction.INFO, "", "Connecting to Haylou Solar LS05"),
            LogEntry(2, millis(9, 41), LogEntry.Direction.INFO, "", "Services discovered: 000055ff"),
            LogEntry(3, millis(9, 41), LogEntry.Direction.TX, "33f1", "A2 01"),
            LogEntry(4, millis(9, 41), LogEntry.Direction.RX, "33f2", "A2 01 54"),
            LogEntry(5, millis(9, 42), LogEntry.Direction.TX, "33f1", "04 07 E8 0C 09"),
            LogEntry(6, millis(9, 42), LogEntry.Direction.RX, "33f2", "04 07 E8 0C 09 00 01 CE"),
            LogEntry(7, millis(9, 43), LogEntry.Direction.TX, "6001", "A2 01 00 11 22 33 44 55 66 77 88 99 AA BB CC DD EE FF 10 20 30 40 50 60", serviceUuid = "60ff", action = "sync"),
            LogEntry(8, millis(9, 43), LogEntry.Direction.RX, "6002", "A2 01 54", serviceUuid = "60ff")
        )
        DebugContent(
            entries = log,
            connectionState = ConnectionState.Connected,
            savedDevice = SavedDevice("C4:7C:8D:12:AB:34", "Haylou Solar LS05"),
            writable = listOf(char),
            unknownPackets = 16,
            packetCount = log.size,
            onBack = null,
            onClear = {},
            onShare = {},
            onSend = { _, _ -> null }
        )
    }

    @Test
    fun packetSheet() = capture("packet_sheet") {
        Box(
            modifier = Modifier
                .background(androidx.compose.material3.MaterialTheme.colorScheme.surface)
                .padding(top = 20.dp)
        ) {
            PacketSheetContent(
                entry = LogEntry(4, millis(9, 41), LogEntry.Direction.RX, "33f2", "A2 01 54"),
                onCopyBytes = {},
                onCopyLine = {}
            )
        }
    }

    @Test
    fun devicePicker() = capture("device_picker") {
        com.solarsync.app.ui.components.DevicePickerContent(
            devices = listOf(
                com.solarsync.app.ble.ScannedDevice("MX Anywhere 3", "D4:11:22:33:44:55", -75),
                com.solarsync.app.ble.ScannedDevice("AirPods", "AA:BB:CC:DD:EE:FF", -60),
                com.solarsync.app.ble.ScannedDevice(
                    "Haylou Solar", "C4:7C:8D:12:AB:34", null,
                    com.solarsync.app.ble.ScannedDevice.Source.PAIRED
                )
            ),
            isScanning = false,
            errorMessage = null,
            onSelect = {},
            onRescan = {}
        )
    }

    @Composable
    private fun SharedPieces() {
        val spot = com.solarsync.app.ui.theme.LocalSpotlight.current
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    "Heart", Icons.Rounded.Favorite, "72", Modifier.weight(1f).heightIn(min = 170.dp), unit = "bpm",
                    container = spot.heartCard, tint = spot.heart, sub = "Resting 58", onClick = {}
                ) { ThinBars(listOf(3f, 5f, 4f, 7f, 6f, 8f, 5f, 9f, 6f, 7f), spot.heart, "Heart", Modifier.fillMaxWidth().height(36.dp)) }
                MetricTile(
                    "Sleep", Icons.Rounded.Bedtime, "7h 24m", Modifier.weight(1f).fillMaxHeight(),
                    container = spot.sleepCard, tint = spot.light, sub = "Goal 8h"
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Active", Icons.Rounded.LocalFireDepartment, "24", Modifier.weight(1f), unit = "min", container = spot.activeCard, tint = spot.active)
                MetricTile("Steps", Icons.Rounded.DirectionsWalk, "6,420", Modifier.weight(1f))
            }
            Gauge(0.72f, Modifier.width(280.dp).align(Alignment.CenterHorizontally), description = "Score 72 of 100") {
                Text("72", style = SpotType.display, color = spot.text)
            }
            StatusBanner("Reconnecting to your watch", spot.warn, actionLabel = "Cancel", onAction = {})
            StatusBanner("Could not connect", MaterialTheme.colorScheme.error, onDismiss = {})
            SettingsCard("Grouped rows", note = "Connected pieces with leading icons.") {
                ActionRow("Action", onClick = {}, subtitle = "With a subtitle", icon = Icons.Rounded.Favorite)
                SettingsDivider()
                SwitchRow("Switch", true, {}, icon = Icons.Rounded.Bedtime)
                SettingsDivider()
                StepperRow("Stepper", "10 min", {}, {}, icon = Icons.Rounded.LocalFireDepartment)
                SettingsDivider()
                ChoiceRow("Choice", listOf(1 to "One", 2 to "Two"), 1, {}, icon = Icons.Rounded.DirectionsWalk)
                SettingsDivider()
                InfoRow("Info", "A long value that has to wrap onto a second line", icon = Icons.Rounded.Favorite)
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xxhdpi")
    fun components() = capture("components") { SharedPieces() }

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xxhdpi")
    fun componentsLight() = capture("components_light", themeMode = ThemeMode.LIGHT) { SharedPieces() }
}
