package com.solarsync.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.solarsync.app.ble.GattCharInfo
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.LogEntry
import com.solarsync.app.ble.SavedDevice
import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.repository.SensorRepository.AllTimeStats
import com.solarsync.app.repository.SensorRepository.TodayStats
import com.solarsync.app.ui.Routes
import com.solarsync.app.ui.SolarBottomBar
import com.solarsync.app.ui.screens.*
import com.solarsync.app.ui.theme.DeepSpace
import com.solarsync.app.ui.theme.SolarSyncTheme
import com.solarsync.app.viewmodel.HeartRateViewModel
import com.solarsync.app.viewmodel.StepsViewModel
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
            val base = 66 + 10 * sin(i / 9.0) + if (i in 30..36) 38 else 0
            HeartRateEntity(
                timestamp = millis(minutes / 60, minutes % 60),
                bpm = (base + random.nextInt(-3, 4)).toInt().coerceIn(54, 128),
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

    private fun fakeBattery(): List<BatteryEntity> =
        (0..10).map { BatteryEntity(millis(7 + it, 15), 96 - it * 1 - if (it > 6) 1 else 0) }

    private fun fakeSummaries(): List<DailySummaryEntity> {
        val steps = listOf(6420, 8210, 9540, 5120, 7380, 10320, 4210, 6890, 8750, 7020, 11200, 5630, 8020, 9100, 6240, 7740)
        return steps.mapIndexed { i, s ->
            DailySummaryEntity(
                date = today.minusDays(i.toLong()).toString(),
                totalSteps = s,
                avgHeartRate = 68f + (i * 7 % 9),
                maxHeartRate = 120 + i % 9,
                minHeartRate = 52 + i % 5,
                activeMinutes = s / 100,
                lastUpdated = 0L
            )
        }
    }

    private val stats = TodayStats(
        totalSteps = 6420, avgHeartRate = 72f, maxHeartRate = 128, minHeartRate = 54,
        runSteps = 980, walkSteps = 5440
    )

    private fun capture(name: String, content: @Composable ColumnScope.() -> Unit) {
        composeRule.setContent {
            SolarSyncTheme {
                Column(modifier = Modifier.fillMaxSize().background(DeepSpace)) { content() }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun ColumnScope.Framed(route: String, body: @Composable () -> Unit) {
        Box(modifier = Modifier.weight(1f)) { body() }
        SolarBottomBar(selectedRoute = route, onTabClick = {})
    }

    @Composable
    private fun Dashboard(
        hour: Int,
        state: ConnectionState = ConnectionState.Connected,
        withData: Boolean = true,
        battery: Int? = 84,
        saved: Boolean = true
    ) {
        DashboardContent(
            connectionState = state,
            deviceLabel = "Haylou Solar LS05",
            hasSavedDevice = saved,
            batteryLevel = battery,
            isSyncing = false,
            stats = if (withData) stats else TodayStats(0, 0f, 0, 0, 0, 0),
            activeMinutes = if (withData) 24 else 0,
            heartRates = if (withData) fakeHeartRates() else emptyList(),
            steps = if (withData) fakeSteps() else emptyList(),
            onConnectClick = {}, onDisconnectClick = {}, onForgetClick = {}, onSyncClick = {},
            onNavigateToHeartRate = {}, onNavigateToSteps = {}, onNavigateToBattery = {}, onNavigateToDebug = {},
            hour = hour,
            date = today
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun dashboardMorning() = capture("dashboard_morning") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 8) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun dashboardAfternoon() = capture("dashboard_afternoon") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 14) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun dashboardDusk() = capture("dashboard_dusk") {
        Framed(Routes.DASHBOARD) { Dashboard(hour = 18) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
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
    fun dashboardReconnectingWithData() = capture("dashboard_reconnecting") {
        Framed(Routes.DASHBOARD) {
            Dashboard(hour = 15, state = ConnectionState.Reconnecting(2), battery = 14)
        }
    }

    @Test
    fun heartRate() = capture("heart_rate") {
        val rates = fakeHeartRates()
        Framed(Routes.HEART_RATE) {
            HeartRateContent(
                heartRates = rates.reversed(),
                stats = HeartRateViewModel.HrStats(72f, rates.maxOf { it.bpm }, rates.minOf { it.bpm }),
                onBack = null,
                onSyncClick = {}
            )
        }
    }

    @Test
    fun heartRateEmpty() = capture("heart_rate_empty") {
        Framed(Routes.HEART_RATE) {
            HeartRateContent(emptyList(), HeartRateViewModel.HrStats(0f, 0, 0), onBack = null, onSyncClick = {})
        }
    }

    @Test
    fun steps() = capture("steps") {
        Framed(Routes.STEPS) {
            StepsContent(
                steps = fakeSteps(),
                stats = StepsViewModel.StepStats(6420, 980, 5440, 535f),
                onBack = null,
                onSyncClick = {}
            )
        }
    }

    @Test
    fun battery() = capture("battery") {
        Framed(Routes.BATTERY) {
            BatteryContent(
                batteryHistory = fakeBattery(),
                currentBattery = 84,
                drainRate = 1.1f,
                onBack = {},
                onSyncClick = {}
            )
        }
    }

    @Test
    fun history() = capture("history") {
        Framed(Routes.HISTORY) {
            HistoryContent(
                dailySummaries = fakeSummaries(),
                allTimeStats = AllTimeStats(totalSteps = 118_430, daysTracked = 16),
                onBack = null
            )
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
            LogEntry(6, millis(9, 42), LogEntry.Direction.RX, "33f2", "04 07 E8 0C 09 00 01 CE")
        )
        DebugContent(
            entries = log,
            connectionState = ConnectionState.Connected,
            savedDevice = SavedDevice("C4:7C:8D:12:AB:34", "Haylou Solar LS05"),
            writable = listOf(char),
            onBack = null,
            onClear = {},
            onShare = {},
            onSend = { _, _ -> null }
        )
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
}
