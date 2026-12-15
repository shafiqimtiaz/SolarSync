package com.solarsync.app.ui.screens

import com.solarsync.app.ui.theme.bestOn
import android.Manifest
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.alpha
import com.solarsync.app.weather.PhoneLocation
import com.solarsync.app.ui.theme.Ink
import com.solarsync.app.ui.theme.ThemeMode
import com.solarsync.app.ui.theme.Accent
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectableGroup
import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.clockFormat
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.solarsync.app.settings.AppIconCache
import androidx.compose.ui.platform.LocalDensity
import com.solarsync.app.ble.AckState
import com.solarsync.app.ble.Gender
import com.solarsync.app.ble.WatchSetting
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ble.Ls05Language
import com.solarsync.app.domain.formatCount
import com.solarsync.app.health.HealthConnectUi
import com.solarsync.app.health.healthSummary
import com.solarsync.app.settings.AppEntry
import com.solarsync.app.ui.components.*
import com.solarsync.app.viewmodel.SettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the Settings screen shows. */
@Immutable
data class SettingsState(
    val heightCm: Int = 170,
    val weightKg: Int = 70,
    val age: Int = 30,
    val gender: Gender = Gender.MALE,
    val stepGoal: Int = 8000,
    val metric: Boolean = true,
    val is24h: Boolean = true,
    val liftWrist: Boolean = true,
    val screenTimeoutSec: Int = 5,
    val hrMonitoring: Boolean = true,
    val forwardNotifications: Boolean = false,
    val notificationAccess: Boolean = false,
    val forwardedApps: Set<String> = emptySet(),
    val findPhone: Boolean = true,
    val musicControl: Boolean = true,
    val inactivityReminder: Boolean = false,
    val weatherEnabled: Boolean = false,
    val weatherCity: String = "",
    val weatherStatus: String? = null,
    val sendingWeather: Boolean = false,
    val autoConnect: Boolean = true,
    val syncIntervalMin: Int = 30,
    val watchName: String? = null,
    val firmware: String? = null,
    val appVersion: String = "",
    /** "All set" / "2 things to fix"; null while the first check runs. */
    val healthSummary: String? = null,
    val healthConnect: HealthConnectUi = HealthConnectUi(),
    /** The saved or connected watch is an LS05-1. */
    val watchIsLs05: Boolean = false,
    val watchLanguage: Int? = null,
    val quietHoursEnabled: Boolean = false,
    /** Minutes after midnight. */
    val quietStartMin: Int = 22 * 60,
    val quietEndMin: Int = 7 * 60,
    /** Sit-too-long reminder on the watch; times are minutes after midnight. */
    val sedentaryEnabled: Boolean = false,
    val sedentaryIntervalMin: Int = 60,
    val sedentaryStartMin: Int = 9 * 60,
    val sedentaryEndMin: Int = 18 * 60,
    val sedentarySkipLunch: Boolean = true,
    /** Heart-rate alert in bpm; 0 means off. */
    val hrHighAlert: Int = 0,
    val hrLowAlert: Int = 0,
    /** The watch buzzes when it loses the phone. */
    val lostWarning: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.SUN,
    val watchConnected: Boolean = false,
    /** How the LS05-1 answered each setting sent on this connection. */
    val watchAcks: Map<WatchSetting, AckState> = emptyMap()
)

/** What the Settings screen can do. Every function defaults to doing nothing (previews, tests). */
interface SettingsActions {
    fun setHeight(v: Int) {}
    fun setWeight(v: Int) {}
    fun setAge(v: Int) {}
    fun setGender(v: Gender) {}
    fun setStepGoal(v: Int) {}
    fun setMetric(v: Boolean) {}
    fun setIs24h(v: Boolean) {}
    fun setThemeMode(v: ThemeMode) {}
    fun setAccent(v: Accent) {}
    fun setLiftWrist(v: Boolean) {}
    fun setScreenTimeout(v: Int) {}
    fun setHrMonitoring(v: Boolean) {}
    fun setForwardNotifications(v: Boolean) {}
    fun setQuietHoursEnabled(v: Boolean) {}
    fun setQuietStart(minuteOfDay: Int) {}
    fun setQuietEnd(minuteOfDay: Int) {}
    fun setWatchLanguage(id: Int?) {}
    fun openNotificationAccess() {}
    fun toggleApp(packageName: String) {}
    fun setFindPhone(v: Boolean) {}
    fun setMusicControl(v: Boolean) {}
    fun setInactivityReminder(v: Boolean) {}
    fun setWeatherEnabled(v: Boolean) {}
    fun setWeatherCity(v: String) {}
    fun sendWeatherNow() {}
    fun setAutoConnect(v: Boolean) {}
    fun setSyncInterval(v: Int) {}
    fun setSedentaryEnabled(v: Boolean) {}
    fun setSedentaryInterval(v: Int) {}
    fun setSedentaryStart(minuteOfDay: Int) {}
    fun setSedentaryEnd(minuteOfDay: Int) {}
    fun setSedentarySkipLunch(v: Boolean) {}
    fun setHrHighAlert(bpm: Int) {}
    fun setHrLowAlert(bpm: Int) {}
    fun setLostWarning(v: Boolean) {}
    fun openBluetoothLog() {}
    fun openConnectionHealth() {}
    fun openAutomation() {}
    fun setHealthConnect(v: Boolean) {}
    fun requestHealthAccess() {}
    fun forgetWatch() {}
    fun exportCsv() {}
    fun deleteAllData() {}
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenAutomation: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = viewModel.settings

    var notificationAccess by remember { mutableStateOf(hasNotificationAccess(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationAccess = hasNotificationAccess(context)
        viewModel.refreshHealth()
        viewModel.refreshHealthConnect()
    }

    val heightCm by s.heightCm.collectAsStateWithLifecycle()
    val weightKg by s.weightKg.collectAsStateWithLifecycle()
    val age by s.age.collectAsStateWithLifecycle()
    val gender by s.gender.collectAsStateWithLifecycle()
    val stepGoal by s.stepGoal.collectAsStateWithLifecycle()
    val metric by s.metric.collectAsStateWithLifecycle()
    val is24h by s.is24h.collectAsStateWithLifecycle()
    val themeMode by s.themeMode.collectAsStateWithLifecycle()
    val accent by s.accent.collectAsStateWithLifecycle()
    val liftWrist by s.liftWrist.collectAsStateWithLifecycle()
    val screenTimeout by s.screenTimeoutSec.collectAsStateWithLifecycle()
    val hrMonitoring by s.hrMonitoring.collectAsStateWithLifecycle()
    val forward by s.forwardNotifications.collectAsStateWithLifecycle()
    val quietEnabled by s.quietHoursEnabled.collectAsStateWithLifecycle()
    val quietStart by s.quietStartMin.collectAsStateWithLifecycle()
    val quietEnd by s.quietEndMin.collectAsStateWithLifecycle()
    val sedentary by s.sedentary.collectAsStateWithLifecycle()
    val hrHighAlert by s.hrHighAlert.collectAsStateWithLifecycle()
    val hrLowAlert by s.hrLowAlert.collectAsStateWithLifecycle()
    val lostWarning by s.lostWarning.collectAsStateWithLifecycle()
    val watchLanguage by s.watchLanguage.collectAsStateWithLifecycle()
    val watchIsLs05 by viewModel.watchIsLs05.collectAsStateWithLifecycle()
    val watchConnected by viewModel.watchConnected.collectAsStateWithLifecycle()
    val watchAcks by viewModel.settingAcks.collectAsStateWithLifecycle()
    val forwardedApps by s.forwardedApps.collectAsStateWithLifecycle()
    val findPhone by s.findPhone.collectAsStateWithLifecycle()
    val musicControl by s.musicControl.collectAsStateWithLifecycle()
    val inactivity by s.inactivityReminder.collectAsStateWithLifecycle()
    val weatherEnabled by s.weatherEnabled.collectAsStateWithLifecycle()
    val weatherCity by s.weatherCity.collectAsStateWithLifecycle()
    val autoConnect by s.autoConnect.collectAsStateWithLifecycle()
    val syncInterval by s.syncIntervalMin.collectAsStateWithLifecycle()
    val weatherStatus by viewModel.weatherStatus.collectAsStateWithLifecycle()
    val sendingWeather by viewModel.sendingWeather.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val savedDevice by viewModel.savedDevice.collectAsStateWithLifecycle()
    val firmware by viewModel.firmwareVersion.collectAsStateWithLifecycle()
    val healthItems by viewModel.healthItems.collectAsStateWithLifecycle()
    val healthConnectUi by viewModel.healthConnect.collectAsStateWithLifecycle()

    val healthLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(viewModel.healthPermissions())) viewModel.syncHealthConnect()
        else viewModel.healthAccessDenied()
    }

    val state = SettingsState(
        heightCm, weightKg, age, gender, stepGoal, metric, is24h, liftWrist, screenTimeout, hrMonitoring,
        forward, notificationAccess, forwardedApps, findPhone, musicControl, inactivity,
        weatherEnabled, weatherCity, weatherStatus, sendingWeather, autoConnect, syncInterval,
        savedDevice?.name ?: savedDevice?.address, firmware, appVersionName(context),
        healthItems?.let { healthSummary(it) },
        healthConnect = healthConnectUi,
        watchIsLs05 = watchIsLs05,
        watchLanguage = watchLanguage,
        quietHoursEnabled = quietEnabled,
        quietStartMin = quietStart,
        quietEndMin = quietEnd,
        sedentaryEnabled = sedentary.enabled,
        sedentaryIntervalMin = sedentary.intervalMin,
        sedentaryStartMin = sedentary.startMin,
        sedentaryEndMin = sedentary.endMin,
        sedentarySkipLunch = sedentary.skipLunch,
        hrHighAlert = hrHighAlert,
        hrLowAlert = hrLowAlert,
        lostWarning = lostWarning,
        themeMode = themeMode,
        accent = accent,
        watchConnected = watchConnected,
        watchAcks = watchAcks
    )

    val actions = remember(viewModel, onOpenDebug, onOpenHealth) {
        object : SettingsActions {
            override fun setHeight(v: Int) = s.setHeightCm(v)
            override fun setWeight(v: Int) = s.setWeightKg(v)
            override fun setAge(v: Int) = s.setAge(v)
            override fun setGender(v: Gender) = s.setGender(v)
            override fun setStepGoal(v: Int) = s.setStepGoal(v)
            override fun setMetric(v: Boolean) = s.setMetric(v)
            override fun setIs24h(v: Boolean) = s.setIs24h(v)
            override fun setThemeMode(v: ThemeMode) = s.setThemeMode(v)
            override fun setAccent(v: Accent) = s.setAccent(v)
            override fun setLiftWrist(v: Boolean) = s.setLiftWrist(v)
            override fun setScreenTimeout(v: Int) = s.setScreenTimeoutSec(v)
            override fun setHrMonitoring(v: Boolean) = s.setHrMonitoring(v)
            override fun setForwardNotifications(v: Boolean) = s.setForwardNotifications(v)
            override fun setQuietHoursEnabled(v: Boolean) = s.setQuietHoursEnabled(v)
            override fun setQuietStart(minuteOfDay: Int) = s.setQuietStartMin(minuteOfDay)
            override fun setQuietEnd(minuteOfDay: Int) = s.setQuietEndMin(minuteOfDay)
            override fun setWatchLanguage(id: Int?) = s.setWatchLanguage(id)
            override fun openNotificationAccess() {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            override fun toggleApp(packageName: String) {
                val current = s.forwardedApps.value
                s.setForwardedApps(if (packageName in current) current - packageName else current + packageName)
            }
            override fun setFindPhone(v: Boolean) = s.setFindPhone(v)
            override fun setMusicControl(v: Boolean) = s.setMusicControl(v)
            override fun setInactivityReminder(v: Boolean) = s.setInactivityReminder(v)
            override fun setWeatherEnabled(v: Boolean) = s.setWeatherEnabled(v)
            override fun setWeatherCity(v: String) = s.setWeatherCity(v)
            override fun sendWeatherNow() = viewModel.sendWeatherNow()
            override fun setAutoConnect(v: Boolean) = s.setAutoConnect(v)
            override fun setSyncInterval(v: Int) = s.setSyncIntervalMin(v)
            override fun setSedentaryEnabled(v: Boolean) = s.setSedentaryEnabled(v)
            override fun setSedentaryInterval(v: Int) = s.setSedentaryIntervalMin(v)
            override fun setSedentaryStart(minuteOfDay: Int) = s.setSedentaryStartMin(minuteOfDay)
            override fun setSedentaryEnd(minuteOfDay: Int) = s.setSedentaryEndMin(minuteOfDay)
            override fun setSedentarySkipLunch(v: Boolean) = s.setSedentarySkipLunch(v)
            override fun setHrHighAlert(bpm: Int) = s.setHrHighAlert(bpm)
            override fun setHrLowAlert(bpm: Int) = s.setHrLowAlert(bpm)
            override fun setLostWarning(v: Boolean) = s.setLostWarning(v)
            override fun openBluetoothLog() = onOpenDebug()
            override fun openConnectionHealth() = onOpenHealth()
            override fun openAutomation() = onOpenAutomation()
            override fun setHealthConnect(v: Boolean) = viewModel.setHealthConnectEnabled(v)
            override fun requestHealthAccess() = healthLauncher.launch(viewModel.healthPermissions())
            override fun forgetWatch() = viewModel.forgetWatch()
            override fun exportCsv() {
                scope.launch {
                    try {
                        shareExport(context, viewModel.exportCsv())
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            override fun deleteAllData() = viewModel.deleteAllData()
        }
    }

    SettingsContent(state = state, actions = actions, apps = apps, onBack = onBack)
}

private fun hasNotificationAccess(context: Context): Boolean =
    context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

private fun shareExport(context: Context, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "SolarSync data export")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export data"))
}

private enum class Confirm { FORGET, DELETE }

private enum class QuietEdge { START, END }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    state: SettingsState,
    actions: SettingsActions,
    apps: List<AppEntry>?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    var confirm by rememberSaveable { mutableStateOf<Confirm?>(null) }
    var showApps by rememberSaveable { mutableStateOf(false) }
    var showLanguages by rememberSaveable { mutableStateOf(false) }

    if (showApps) {
        ModalBottomSheet(
            onDismissRequest = { showApps = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AppPickerContent(apps, state.forwardedApps, actions::toggleApp, modifier = Modifier.fillMaxHeight(0.92f))
        }
    }
    if (showLanguages) {
        LanguageDialog(
            state.watchLanguage,
            onSelect = { showLanguages = false; actions.setWatchLanguage(it) },
            onDismiss = { showLanguages = false }
        )
    }
    confirm?.let { what ->
        val forget = what == Confirm.FORGET
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (forget) "Forget this watch?" else "Delete all data?") },
            text = {
                Text(
                    if (forget) "SolarSync will disconnect and stop looking for ${state.watchName ?: "the watch"}. On Android 16 and later the watch is also unpaired from Bluetooth; on older versions remove it in Bluetooth settings if needed. Your saved data stays."
                    else "This removes all steps, heart rate, workouts and daily summaries stored on this phone. It can't be undone. Your settings stay."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (forget) actions.forgetWatch() else actions.deleteAllData()
                }) {
                    Text(if (forget) "Forget" else "Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Settings", onBack = onBack)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "ProfileCard", contentType = "card") { ProfileCard(state, actions) }
            item(key = "GoalsCard", contentType = "card") { GoalsCard(state, actions) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item(key = "AppearanceCard", contentType = "card") { AppearanceCard(state, actions) }
            }
            item(key = "WatchCard", contentType = "card") { WatchCard(state, actions, onPickLanguage = { showLanguages = true }) }
            item(key = "NotificationsCard", contentType = "card") { NotificationsCard(state, actions, onPickApps = { showApps = true }) }
            item(key = "PhoneCard", contentType = "card") { PhoneCard(state, actions) }
            item(key = "HealthConnectCard", contentType = "card") { HealthConnectCard(state.healthConnect, actions) }
            item(key = "RemindersCard", contentType = "card") { RemindersCard(state, actions) }
            item(key = "WeatherCard", contentType = "card") { WeatherCard(state, actions) }
            item(key = "ConnectionCard", contentType = "card") { ConnectionCard(state, actions, onForget = { confirm = Confirm.FORGET }) }
            item(key = "DataCard", contentType = "card") { DataCard(actions, onDelete = { confirm = Confirm.DELETE }) }
            item(key = "AboutCard", contentType = "card") { AboutCard(state) }
        }
    }
}

@Composable
private fun ProfileCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Profile", note = "Used for distance, calories and heart-rate zones in this app.") {
        StepperRow(
            "Height", "${state.heightCm} cm",
            onMinus = { actions.setHeight(state.heightCm - 1) }, onPlus = { actions.setHeight(state.heightCm + 1) },
            canMinus = state.heightCm > 100, canPlus = state.heightCm < 230
        )
        SettingsDivider()
        StepperRow(
            "Weight", "${state.weightKg} kg",
            onMinus = { actions.setWeight(state.weightKg - 1) }, onPlus = { actions.setWeight(state.weightKg + 1) },
            canMinus = state.weightKg > 30, canPlus = state.weightKg < 200
        )
        SettingsDivider()
        StepperRow(
            "Age", "${state.age} years",
            onMinus = { actions.setAge(state.age - 1) }, onPlus = { actions.setAge(state.age + 1) },
            canMinus = state.age > 10, canPlus = state.age < 100
        )
        SettingsDivider()
        ChoiceRow(
            title = "Gender",
            options = listOf(Gender.MALE to "Male", Gender.FEMALE to "Female"),
            selected = state.gender,
            onSelect = actions::setGender
        )
    }
}

@Composable
private fun GoalsCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Goals") {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily step goal", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("${formatCount(state.stepGoal)} steps", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
            }
            // Follows the finger locally and saves once on release, instead of writing preferences on every step.
            var dragValue by remember(state.stepGoal) { mutableFloatStateOf(state.stepGoal.toFloat()) }
            Slider(
                value = dragValue.coerceIn(2000f, 20000f),
                onValueChange = { dragValue = (it / 500f).roundToInt() * 500f },
                onValueChangeFinished = { actions.setStepGoal(dragValue.roundToInt()) },
                modifier = Modifier.semantics { contentDescription = "Daily step goal" },
                valueRange = 2000f..20000f,
                steps = 35,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun AppearanceCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Appearance") {
        ChoiceRow(
            title = "Theme",
            options = ThemeMode.entries.map { it to it.label },
            selected = state.themeMode,
            onSelect = actions::setThemeMode
        )
        SettingsDivider()
        AccentRow(selected = state.accent, onSelect = actions::setAccent)
    }
}

/** System is offered only where the phone has an accent to give (Android 12+). */
private val accentChoices: List<Accent> =
    Accent.entries.filter { it != Accent.SYSTEM || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }

private val SystemSwatch = Brush.sweepGradient(
    listOf(Color(0xFFFF6B1A), Color(0xFFFFC727), Color(0xFF3DDC97), Color(0xFF4DB8FF), Color(0xFFA98BFF), Color(0xFFFF6FB5), Color(0xFFFF6B1A))
)

@Composable
private fun AccentRow(selected: Accent, onSelect: (Accent) -> Unit) {
    val ring = MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text("Accent", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            if (selected == Accent.SYSTEM) "System: matches your phone's colours" else selected.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            accentChoices.forEach { accent ->
                val chosen = accent == selected
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .then(if (chosen) Modifier.border(2.dp, ring, CircleShape) else Modifier)
                        .padding(if (chosen) 4.dp else 0.dp)
                        .clip(CircleShape)
                        .then(
                            when (accent) {
                                Accent.SYSTEM -> Modifier.background(SystemSwatch)
                                else -> Modifier.background(accent.color)
                            }
                        )
                        .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(accent) })
                        .semantics { contentDescription = "${accent.label} accent" },
                    contentAlignment = Alignment.Center
                ) {
                    if (chosen) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = if (accent == Accent.SYSTEM) Ink else bestOn(accent.color), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchCard(state: SettingsState, actions: SettingsActions, onPickLanguage: () -> Unit) {
    SettingsCard(
        "On the watch",
        note = "Sent to the watch when it connects and whenever you change one.",
        trailing = if (state.watchIsLs05) ({ WatchSyncPill(state.watchConnected, state.watchAcks) }) else null
    ) {
        val ack = { setting: WatchSetting -> if (state.watchIsLs05 && state.watchConnected) state.watchAcks[setting] else null }
        ChoiceRow(
            title = "Units",
            subtitle = "For distance and on the watch",
            options = listOf(true to "Metric", false to "Imperial"),
            selected = state.metric,
            onSelect = actions::setMetric
        )
        SettingsDivider()
        SwitchRow(
            "24-hour time", state.is24h, actions::setIs24h,
            subtitle = "Times in the app and on the watch"
        )
        AckNote(ack(WatchSetting.DISPLAY))
        SettingsDivider()
        ActionRow(
            "Watch language", onClick = onPickLanguage,
            subtitle = Ls05Language.NAMES.firstOrNull { it.first == state.watchLanguage }?.second ?: "Same as the phone"
        )
        SettingsDivider()
        SwitchRow(
            "Raise to wake", state.liftWrist, actions::setLiftWrist,
            subtitle = "Turns the screen on when you lift your wrist"
        )
        SettingsDivider()
        ChoiceRow(
            title = "Screen on time",
            options = listOf(5 to "5 s", 10 to "10 s", 15 to "15 s"),
            selected = state.screenTimeoutSec,
            onSelect = actions::setScreenTimeout
        )
        SettingsDivider()
        StepperRow(
            "Heart rate above",
            if (state.hrHighAlert > 0) "${state.hrHighAlert} bpm" else "Off",
            onMinus = { actions.setHrHighAlert(if (state.hrHighAlert <= 105) 0 else state.hrHighAlert - 5) },
            onPlus = { actions.setHrHighAlert(if (state.hrHighAlert == 0) 150 else minOf(220, state.hrHighAlert + 5)) },
            canPlus = state.hrHighAlert < 220
        )
        SettingsDivider()
        StepperRow(
            "Heart rate below",
            if (state.hrLowAlert > 0) "${state.hrLowAlert} bpm" else "Off",
            onMinus = { actions.setHrLowAlert(if (state.hrLowAlert <= 45) 0 else state.hrLowAlert - 5) },
            onPlus = { actions.setHrLowAlert(if (state.hrLowAlert == 0) 50 else minOf(100, state.hrLowAlert + 5)) },
            canPlus = state.hrLowAlert < 100
        )
        SettingsDivider()
        SwitchRow(
            "Phone disconnect alert", state.lostWarning, actions::setLostWarning,
            subtitle = "The watch buzzes when it loses this phone"
        )
        AckNote(ack(WatchSetting.PROFILE))
        SettingsDivider()
        SwitchRow(
            "Continuous heart-rate monitoring", state.hrMonitoring, actions::setHrMonitoring,
            subtitle = "Lets the watch measure heart rate by itself through the day"
        )
        AckNote(ack(WatchSetting.HEART_RATE))
        SettingsDivider()
        SedentaryRows(state, actions)
        AckNote(ack(WatchSetting.SEDENTARY))
    }
}

/** Header pill: whether the watch answered the settings sent on this connection. */
@Composable
private fun WatchSyncPill(connected: Boolean, acks: Map<WatchSetting, AckState>) {
    val spot = LocalSpotlight.current
    val sync = watchSyncSummary(connected, acks)
    val (bg, fg) = when (sync.tone) {
        SyncTone.OK -> spot.selected to spot.onSelected
        SyncTone.WARN -> spot.card to spot.warn
        SyncTone.QUIET -> spot.card to spot.muted
    }
    Text(
        sync.text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .padding(start = 12.dp)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = if (sync.tone == SyncTone.OK) 12.dp else 0.dp, vertical = 6.dp)
    )
}

/** Shown under a group of rows when the watch did not echo what was sent for them. */
@Composable
private fun AckNote(state: AckState?) {
    if (state != AckState.NO_REPLY) return
    Text(
        "The watch didn't confirm this. It may not support it.",
        style = MaterialTheme.typography.bodySmall,
        color = LocalSpotlight.current.warn,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
    )
}

internal enum class SyncTone { OK, WARN, QUIET }
internal data class WatchSyncSummary(val text: String, val tone: SyncTone)

internal fun watchSyncSummary(connected: Boolean, acks: Map<WatchSetting, AckState>): WatchSyncSummary {
    val missing = acks.values.count { it == AckState.NO_REPLY }
    return when {
        !connected -> WatchSyncSummary("Connect to send", SyncTone.QUIET)
        acks.values.any { it == AckState.SENDING } -> WatchSyncSummary("Sending…", SyncTone.QUIET)
        missing > 0 -> WatchSyncSummary("$missing not confirmed", SyncTone.WARN)
        acks.isEmpty() -> WatchSyncSummary("Waiting for watch", SyncTone.QUIET)
        else -> WatchSyncSummary("✓ Set on watch", SyncTone.OK)
    }
}

@Composable
private fun SedentaryRows(state: SettingsState, actions: SettingsActions) {
    var picking by rememberSaveable { mutableStateOf<QuietEdge?>(null) }
    val clock = clockFormat()
    SwitchRow(
        "Sit-too-long reminder", state.sedentaryEnabled, actions::setSedentaryEnabled,
        subtitle = "The watch buzzes when you have not stood up for a while"
    )
    if (state.sedentaryEnabled) {
        SettingsDivider()
        ChoiceRow(
            title = "Remind me every",
            options = listOf(30 to "30 min", 45 to "45 min", 60 to "1 h", 90 to "1.5 h"),
            selected = state.sedentaryIntervalMin,
            onSelect = actions::setSedentaryInterval
        )
        SettingsDivider()
        ActionRow(
            "Active from", onClick = { picking = QuietEdge.START },
            subtitle = LocalTime.ofSecondOfDay(state.sedentaryStartMin * 60L).format(clock), showChevron = false
        )
        SettingsDivider()
        ActionRow(
            "Active until", onClick = { picking = QuietEdge.END },
            subtitle = LocalTime.ofSecondOfDay(state.sedentaryEndMin * 60L).format(clock), showChevron = false
        )
        SettingsDivider()
        SwitchRow(
            "Skip lunch", state.sedentarySkipLunch, actions::setSedentarySkipLunch,
            subtitle = "No reminder during the lunch hour"
        )
    }
    picking?.let { edge ->
        val start = edge == QuietEdge.START
        val minute = if (start) state.sedentaryStartMin else state.sedentaryEndMin
        TimePickerDialog(
            title = if (start) "Reminders start" else "Reminders end",
            hour = minute / 60, minute = minute % 60, is24h = LocalIs24Hour.current,
            onConfirm = { h, m ->
                picking = null
                if (start) actions.setSedentaryStart(h * 60 + m) else actions.setSedentaryEnd(h * 60 + m)
            },
            onDismiss = { picking = null }
        )
    }
}

@Composable
private fun LanguageDialog(selected: Int?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    val options = listOf<Pair<Int?, String>>(null to "Same as the phone") + Ls05Language.NAMES
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watch language") },
        text = {
            LazyColumn {
                items(options, key = { it.first ?: 0 }) { (id, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = id == selected, role = Role.RadioButton, onClick = { onSelect(id) }),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = id == selected, onClick = null)
                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun NotificationsCard(state: SettingsState, actions: SettingsActions, onPickApps: () -> Unit) {
    SettingsCard("Notifications to watch", note = "Shows notifications from the apps you pick on your watch.") {
        SwitchRow("Send notifications to watch", state.forwardNotifications, actions::setForwardNotifications)
        if (state.forwardNotifications && !state.notificationAccess) {
            SettingsDivider()
            ActionRow(
                title = "Allow notification access",
                subtitle = "Android needs your OK before SolarSync can read notifications. Opens Android settings.",
                onClick = actions::openNotificationAccess,
                titleColor = MaterialTheme.colorScheme.primary
            )
        }
        if (state.forwardNotifications) {
            SettingsDivider()
            ActionRow(
                title = "Apps",
                subtitle = when (val n = state.forwardedApps.size) {
                    0 -> "None chosen yet"
                    1 -> "1 app chosen"
                    else -> "$n apps chosen"
                },
                onClick = onPickApps
            )
        }
        // Quiet hours also switch the watch itself to Do Not Disturb, so they are shown even when
        // notifications are not forwarded.
        SettingsDivider()
        SwitchRow(
            "Quiet hours", state.quietHoursEnabled, actions::setQuietHoursEnabled,
            subtitle = "Nothing is sent to the watch in this window, calls included. The watch also stays quiet."
        )
        AckNote(if (state.watchIsLs05 && state.watchConnected) state.watchAcks[WatchSetting.DND] else null)
        if (state.quietHoursEnabled) {
            var picking by rememberSaveable { mutableStateOf<QuietEdge?>(null) }
            val clock = clockFormat()
            SettingsDivider()
            ActionRow(
                "Starts", onClick = { picking = QuietEdge.START },
                subtitle = LocalTime.ofSecondOfDay(state.quietStartMin * 60L).format(clock), showChevron = false
            )
            SettingsDivider()
            ActionRow(
                "Ends", onClick = { picking = QuietEdge.END },
                subtitle = LocalTime.ofSecondOfDay(state.quietEndMin * 60L).format(clock), showChevron = false
            )
            picking?.let { edge ->
                val start = edge == QuietEdge.START
                val minute = if (start) state.quietStartMin else state.quietEndMin
                TimePickerDialog(
                    title = if (start) "Quiet hours start" else "Quiet hours end",
                    hour = minute / 60, minute = minute % 60, is24h = LocalIs24Hour.current,
                    onConfirm = { h, m ->
                        picking = null
                        if (start) actions.setQuietStart(h * 60 + m) else actions.setQuietEnd(h * 60 + m)
                    },
                    onDismiss = { picking = null }
                )
            }
        }
    }
}

@Composable
private fun PhoneCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Phone") {
        ActionRow(
            "Automation", onClick = actions::openAutomation,
            subtitle = "Rules, webhook and macro pad"
        )
        SettingsDivider()
        SwitchRow("Find my phone", state.findPhone, actions::setFindPhone, subtitle = "Rings this phone when you ask from the watch")
        SettingsDivider()
        SwitchRow("Music controls from the watch", state.musicControl, actions::setMusicControl, subtitle = "Play, pause and skip tracks")
    }
}

@Composable
private fun RemindersCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Reminders") {
        SwitchRow(
            "Move reminder", state.inactivityReminder, actions::setInactivityReminder,
            subtitle = if (LocalIs24Hour.current) "09:00–21:00, after an hour with no steps" else "9 AM–9 PM, after an hour with no steps"
        )
    }
}

@Composable
private fun WeatherCard(state: SettingsState, actions: SettingsActions) {
    val context = LocalContext.current
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        actions.sendWeatherNow()
    }
    fun askLocation() =
        locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    fun sendWithLocation() {
        if (PhoneLocation.hasPermission(context)) actions.sendWeatherNow() else askLocation()
    }
    SettingsCard(
        "Weather on watch",
        note = "Forecast from Open-Meteo, refreshed every 2 hours while the watch is connected and on every pull to refresh. " +
            "Your city name, or your phone's approximate location when no city is set, is sent to Open-Meteo."
    ) {
        SwitchRow("Send weather to watch", state.weatherEnabled, { on ->
            actions.setWeatherEnabled(on)
            if (on && state.weatherCity.isBlank()) sendWithLocation()
        })
        if (state.weatherEnabled) {
            var city by rememberSaveable(state.weatherCity) { mutableStateOf(state.weatherCity) }
            // Save after a short pause so each keystroke doesn't trigger a new lookup.
            LaunchedEffect(city) {
                if (city != state.weatherCity) {
                    delay(800)
                    actions.setWeatherCity(city)
                    if (city.isBlank() && !PhoneLocation.hasPermission(context)) askLocation()
                }
            }
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City (empty: phone location)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.sendingWeather) "Sending..." else state.weatherStatus ?: "Not sent yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun HealthConnectCard(ui: HealthConnectUi, actions: SettingsActions) {
    SettingsCard(
        "Health Connect",
        note = "Sends heart rate, daily steps and sleep to Health Connect after each sync. SolarSync only writes; it never reads other apps' health data."
    ) {
        if (!ui.available) {
            Text(
                "Health Connect is not installed on this phone. Install it from Google Play to use this feature.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            return@SettingsCard
        }
        SwitchRow("Sync to Health Connect", ui.enabled, actions::setHealthConnect, subtitle = "Off by default")
        if (ui.enabled) {
            SettingsDivider()
            if (!ui.granted) {
                ActionRow(
                    "Allow access", onClick = actions::requestHealthAccess,
                    subtitle = "Health Connect asks you to allow writing heart rate, steps and sleep.",
                    titleColor = MaterialTheme.colorScheme.primary
                )
            } else {
                InfoRow("Last sync", healthSyncText(ui.lastSyncAt, clockFormat()))
            }
        }
        if (ui.busy) {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
        }
        ui.message?.let { text ->
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }
    }
}

private val HEALTH_SYNC_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

private fun healthSyncText(lastSyncAt: Long?, clock: DateTimeFormatter): String =
    if (lastSyncAt == null) "Not yet"
    else Instant.ofEpochMilli(lastSyncAt).atZone(ZoneId.systemDefault()).let { "${HEALTH_SYNC_DAY.format(it)}, ${clock.format(it)}" }

@Composable
private fun ConnectionCard(state: SettingsState, actions: SettingsActions, onForget: () -> Unit) {
    SettingsCard("Connection") {
        ActionRow(
            "Connection health", onClick = actions::openConnectionHealth,
            subtitle = state.healthSummary ?: "Keeps the watch connected in the background"
        )
        SettingsDivider()
        SwitchRow(
            "Connect automatically", state.autoConnect, actions::setAutoConnect,
            subtitle = "Reconnects to your watch when it's in range"
        )
        SettingsDivider()
        ChoiceRow(
            title = "Sync every",
            options = listOf(15 to "15 min", 30 to "30 min", 60 to "60 min"),
            selected = state.syncIntervalMin,
            onSelect = actions::setSyncInterval
        )
        SettingsDivider()
        ActionRow("Bluetooth log", onClick = actions::openBluetoothLog, subtitle = "What the app and the watch send each other")
        if (state.watchName != null) {
            SettingsDivider()
            ActionRow(
                "Forget watch", onClick = onForget,
                subtitle = "Removes the saved watch and its Android registration. On Android 16 and later it also removes the Bluetooth pairing.",
                titleColor = MaterialTheme.colorScheme.error, showChevron = false
            )
        }
    }
}

@Composable
private fun DataCard(actions: SettingsActions, onDelete: () -> Unit) {
    SettingsCard("Data") {
        ActionRow(
            "Export CSV", onClick = actions::exportCsv,
            subtitle = "Steps, heart rate, daily summaries and workouts, in one zip file"
        )
        SettingsDivider()
        ActionRow(
            "Delete all data", onClick = onDelete,
            subtitle = "Removes everything stored from the watch on this phone",
            titleColor = MaterialTheme.colorScheme.error, showChevron = false
        )
    }
}

@Composable
private fun AboutCard(state: SettingsState) {
    SettingsCard("About") {
        InfoRow("App version", state.appVersion)
        SettingsDivider()
        InfoRow("Watch firmware", state.firmware ?: "Not read yet")
        SettingsDivider()
        Text(
            "Unofficial app. Not affiliated with Haylou.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}

/** Search box and a checkbox list of the phone's launchable apps. */
@Composable
fun AppPickerContent(
    apps: List<AppEntry>?,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, query) {
        apps.orEmpty().filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "Apps to send to your watch",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Text(
            "${selected.size} chosen",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
        when {
            apps == null -> Text(
                "Loading apps...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp)
            )
            shown.isEmpty() -> Text(
                "No apps match \"$query\".",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp)
            )
            else -> LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(shown, key = { it.packageName }, contentType = { "app" }) { app ->
                    AppRow(app, checked = app.packageName in selected, onToggle = { onToggle(app.packageName) })
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, checked: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx() }
    // Cached icons show at once; others are decoded on the IO dispatcher and fill in when ready.
    var icon by remember(app.packageName, sizePx) { mutableStateOf(AppIconCache.peek(app.packageName)) }
    LaunchedEffect(app.packageName, sizePx) {
        if (icon == null) icon = AppIconCache.load(context, app.packageName, sizePx)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val loaded = icon
        if (loaded != null) {
            Image(bitmap = loaded, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
        } else {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text(app.label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            app.label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary, checkmarkColor = MaterialTheme.colorScheme.onPrimary)
        )
    }
}
