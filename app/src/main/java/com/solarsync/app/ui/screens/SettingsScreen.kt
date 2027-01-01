package com.solarsync.app.ui.screens

import com.solarsync.app.ui.theme.bestOn
import android.Manifest
import androidx.activity.compose.BackHandler
import com.solarsync.app.health.SystemSettingsLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.alpha
import com.solarsync.app.weather.PhoneLocation
import com.solarsync.app.ui.theme.Ink
import com.solarsync.app.ui.theme.ThemeMode
import com.solarsync.app.ui.theme.Accent
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import com.solarsync.app.ui.theme.LocalSpotlight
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.solarsync.app.ble.AckState
import com.solarsync.app.ble.Gender
import com.solarsync.app.ble.WatchSetting
import com.solarsync.app.domain.formatCount
import com.solarsync.app.health.HealthConnectUi
import com.solarsync.app.health.healthSummary
import com.solarsync.app.settings.AppEntry
import com.solarsync.app.domain.MAPS_PACKAGE
import com.solarsync.app.domain.MapsStatus
import com.solarsync.app.domain.compactDuration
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
    val mapsStatus: MapsStatus? = null,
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
    val bedtimeReminder: Boolean = true,
    val weeklyRecap: Boolean = true,
    val chargeReminder: Boolean = true,
    val sleepGoalMin: Int = 480,
    /** Android is blocking this app's notifications, so the phone reminders cannot show. */
    val notificationsBlocked: Boolean = false,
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
    fun setSleepGoal(minutes: Int) {}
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
    fun setBedtimeReminder(v: Boolean) {}
    fun setWeeklyRecap(v: Boolean) {}
    fun setChargeReminder(v: Boolean) {}
    fun allowNotifications() {}
    fun openBluetoothLog() {}
    fun openConnectionHealth() {}
    fun openAutomation() {}
    fun openAlarms() {}
    fun setHealthConnect(v: Boolean) {}
    fun requestHealthAccess() {}
    fun forgetWatch() {}
    fun exportCsv() {}
    fun backup() {}
    fun restore() {}
    fun deleteAllData() {}
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenAutomation: () -> Unit = {},
    onOpenAlarms: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = viewModel.settings

    var notificationAccess by remember { mutableStateOf(hasNotificationAccess(context)) }
    var notificationsOn by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    // From the "Allow notifications" row a refusal opens Android settings; from a switch it does not.
    var settingsIfRefused by remember { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!granted && settingsIfRefused) SystemSettingsLauncher.notificationSettings(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationAccess = hasNotificationAccess(context)
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        viewModel.refreshHealth()
        viewModel.refreshHealthConnect()
    }

    val heightCm by s.heightCm.collectAsStateWithLifecycle()
    val weightKg by s.weightKg.collectAsStateWithLifecycle()
    val age by s.age.collectAsStateWithLifecycle()
    val gender by s.gender.collectAsStateWithLifecycle()
    val stepGoal by s.stepGoal.collectAsStateWithLifecycle()
    val sleepGoal by s.sleepGoalMin.collectAsStateWithLifecycle()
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
    val bedtimeReminder by s.bedtimeReminder.collectAsStateWithLifecycle()
    val weeklyRecap by s.weeklyRecap.collectAsStateWithLifecycle()
    val chargeReminder by s.chargeReminder.collectAsStateWithLifecycle()
    val watchLanguage by s.watchLanguage.collectAsStateWithLifecycle()
    val watchIsLs05 by viewModel.watchIsLs05.collectAsStateWithLifecycle()
    val watchConnected by viewModel.watchConnected.collectAsStateWithLifecycle()
    val watchAcks by viewModel.settingAcks.collectAsStateWithLifecycle()
    val forwardedApps by s.forwardedApps.collectAsStateWithLifecycle()
    val mapsStatus by s.mapsStatus.collectAsStateWithLifecycle()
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

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val message = try {
                    "Restored ${formatCount(viewModel.restore(uri))} rows"
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "Restore failed: ${e.message}"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    val healthLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(viewModel.healthPermissions())) viewModel.syncHealthConnect()
        else viewModel.healthAccessDenied()
    }

    val state = SettingsState(
        heightCm, weightKg, age, gender, stepGoal, metric, is24h, liftWrist, screenTimeout, hrMonitoring,
        forward, notificationAccess, forwardedApps, mapsStatus,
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
        bedtimeReminder = bedtimeReminder,
        weeklyRecap = weeklyRecap,
        chargeReminder = chargeReminder,
        sleepGoalMin = sleepGoal,
        notificationsBlocked = !notificationsOn,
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
            override fun setSleepGoal(minutes: Int) = s.setSleepGoalMin(minutes)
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
            override fun setBedtimeReminder(v: Boolean) {
                s.setBedtimeReminder(v)
                if (v && !notificationsOn) askForNotifications(fromRow = false)
            }
            override fun setWeeklyRecap(v: Boolean) {
                s.setWeeklyRecap(v)
                if (v && !notificationsOn) askForNotifications(fromRow = false)
            }
            override fun setChargeReminder(v: Boolean) {
                s.setChargeReminder(v)
                if (v && !notificationsOn) askForNotifications(fromRow = false)
            }
            override fun allowNotifications() = askForNotifications(fromRow = true)
            private fun askForNotifications(fromRow: Boolean) {
                settingsIfRefused = fromRow
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else if (fromRow) {
                    SystemSettingsLauncher.notificationSettings(context)
                }
            }
            override fun openBluetoothLog() = onOpenDebug()
            override fun openConnectionHealth() = onOpenHealth()
            override fun openAutomation() = onOpenAutomation()
            override fun openAlarms() = onOpenAlarms()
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
            override fun backup() {
                scope.launch {
                    try {
                        shareExport(context, viewModel.backup(), "SolarSync backup")
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(context, "Backup failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            override fun restore() = restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
            override fun deleteAllData() = viewModel.deleteAllData()
        }
    }

    SettingsContent(state = state, actions = actions, apps = apps, onBack = onBack)
}

private fun hasNotificationAccess(context: Context): Boolean =
    context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

private fun shareExport(context: Context, file: java.io.File, subject: String = "SolarSync data export") {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export data"))
}

private enum class Confirm { FORGET, DELETE }

internal enum class QuietEdge { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    state: SettingsState,
    actions: SettingsActions,
    apps: List<AppEntry>?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    initialPage: SettingsPage? = null
) {
    var page by rememberSaveable { mutableStateOf(initialPage) }
    BackHandler(enabled = page != null) { page = null }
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
                    if (forget) "Disconnects ${state.watchName ?: "the watch"}. Your data stays."
                    else "Deletes all watch data on this phone. This can't be undone."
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
        ScreenHeader(title = page?.title ?: "Settings", onBack = if (page != null) ({ page = null }) else onBack)
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState != null
                (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
            },
            modifier = Modifier.weight(1f),
            label = "settings page"
        ) { shown ->
            LazyColumn(
                state = if (shown == null) listState else rememberLazyListState(),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (shown) {
                    null -> {
                        item(key = "you", contentType = "card") { YouCard(state) { page = SettingsPage.PROFILE } }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            item(key = "appearance", contentType = "card") { AppearanceCard(state, actions) }
                        }
                        item(key = "watch", contentType = "card") {
                            WatchEntryCard(state, actions, onOpen = { page = SettingsPage.WATCH }, onOpenWeather = { page = SettingsPage.WEATHER })
                        }
                        item(key = "notifications", contentType = "card") {
                            NotificationsCard(state, actions, onPickApps = { showApps = true }, onOpenQuiet = { page = SettingsPage.QUIET })
                        }
                        item(key = "reminders", contentType = "card") { PhoneRemindersCard(state, actions) }
                        item(key = "more", contentType = "card") {
                            MoreCard(state, actions, onOpenHealth = { page = SettingsPage.HEALTH }, onOpenAdvanced = { page = SettingsPage.ADVANCED })
                        }
                    }
                    SettingsPage.PROFILE -> {
                        item(key = "profile", contentType = "card") { ProfileCard(state, actions) }
                        item(key = "goals", contentType = "card") { GoalsCard(state, actions) }
                        item(key = "units", contentType = "card") {
                            SettingsCard {
                                ChoiceRow(
                                    title = "Units", icon = Icons.Rounded.Straighten,
                                    options = listOf(true to "Metric", false to "Imperial"),
                                    selected = state.metric,
                                    onSelect = actions::setMetric
                                )
                            }
                        }
                    }
                    SettingsPage.WATCH -> {
                        item(key = "display", contentType = "card") { WatchDisplayCard(state, actions, onPickLanguage = { showLanguages = true }) }
                        item(key = "heart", contentType = "card") { WatchHeartCard(state, actions) }
                        item(key = "reminders", contentType = "card") { WatchRemindersCard(state, actions) }
                    }
                    SettingsPage.QUIET -> item(key = "quiet", contentType = "card") { QuietHoursCard(state, actions) }
                    SettingsPage.WEATHER -> item(key = "weather", contentType = "card") { WeatherCard(state, actions) }
                    SettingsPage.HEALTH -> item(key = "health", contentType = "card") { HealthConnectCard(state.healthConnect, actions) }
                    SettingsPage.ADVANCED -> {
                        item(key = "connection", contentType = "card") { ConnectionCard(state, actions, onForget = { confirm = Confirm.FORGET }) }
                        item(key = "data", contentType = "card") { DataCard(actions, onDelete = { confirm = Confirm.DELETE }) }
                        item(key = "about", contentType = "card") { AboutCard(state) }
                    }
                }
            }
        }
    }
}

/** The sub-pages behind the top-level rows. */
enum class SettingsPage(val title: String) {
    PROFILE("You"), WATCH("Watch settings"), QUIET("Quiet hours"), WEATHER("Weather"), HEALTH("Health Connect"), ADVANCED("Advanced")
}

/** The top of Settings: who you are and what you aim for. Opens the profile page. */
@Composable
private fun YouCard(state: SettingsState, onOpen: () -> Unit) {
    val spot = LocalSpotlight.current
    val units = if (state.metric) "${state.heightCm} cm · ${state.weightKg} kg" else imperialSummary(state.heightCm, state.weightKg)
    // Each figure keeps its unit when large text wraps the line.
    val body = listOf(units, "${state.age} years").joinToString(" · ") { it.replace(' ', '\u00a0') }.replace("\u00a0·\u00a0", " · ")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.card)
            .clickable(onClickLabel = "Open profile and goals", role = Role.Button, onClick = onOpen)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(spot.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = spot.onAccent, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("You", style = SpotType.headline, color = spot.text)
                Text(body, style = SpotType.label, color = spot.muted)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = spot.muted)
        }
        FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Goal(Icons.AutoMirrored.Rounded.DirectionsWalk, formatCount(state.stepGoal), "steps")
            Goal(Icons.Rounded.Bedtime, compactDuration(state.sleepGoalMin), "sleep")
        }
    }
}

@Composable
private fun Goal(icon: ImageVector, value: String, unit: String) {
    val spot = LocalSpotlight.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = spot.accentInk, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(value, style = SpotType.value, color = spot.text)
        Spacer(Modifier.width(4.dp))
        Text(unit, style = SpotType.label, color = spot.muted)
    }
}

private fun imperialSummary(heightCm: Int, weightKg: Int): String {
    val inches = (heightCm / 2.54).roundToInt()
    return "${inches / 12}′${inches % 12}″ · ${(weightKg * 2.20462).roundToInt()} lb"
}

@Composable
private fun WatchEntryCard(state: SettingsState, actions: SettingsActions, onOpen: () -> Unit, onOpenWeather: () -> Unit) {
    SettingsCard(
        "Watch",
        trailing = if (state.watchIsLs05) ({ WatchSyncPill(state.watchConnected, state.watchAcks) }) else null
    ) {
        ActionRow("Watch settings", onClick = onOpen, icon = Icons.Rounded.Watch)
        SettingsDivider()
        ActionRow("Alarms", onClick = actions::openAlarms, icon = Icons.Rounded.Alarm)
        SettingsDivider()
        ActionRow(
            "Weather", onClick = onOpenWeather, icon = Icons.Rounded.WbSunny,
            value = if (!state.weatherEnabled) "Off" else state.weatherCity.ifBlank { "Phone location" }
        )
    }
}

@Composable
private fun MoreCard(state: SettingsState, actions: SettingsActions, onOpenHealth: () -> Unit, onOpenAdvanced: () -> Unit) {
    SettingsCard("More") {
        ActionRow(
            "Health Connect", onClick = onOpenHealth, icon = Icons.Rounded.Favorite,
            value = when {
                !state.healthConnect.available -> "Not installed"
                !state.healthConnect.enabled -> "Off"
                !state.healthConnect.granted -> "Needs access"
                else -> "On"
            }
        )
        SettingsDivider()
        ActionRow("Automation", onClick = actions::openAutomation, icon = Icons.Rounded.Bolt)
        SettingsDivider()
        ActionRow("Advanced", onClick = onOpenAdvanced, icon = Icons.Rounded.Tune)
    }
}

@Composable
private fun ProfileCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard {
        StepperRow(
            "Height", "${state.heightCm} cm", icon = Icons.Rounded.Height,
            onMinus = { actions.setHeight(state.heightCm - 1) }, onPlus = { actions.setHeight(state.heightCm + 1) },
            canMinus = state.heightCm > 100, canPlus = state.heightCm < 230
        )
        SettingsDivider()
        StepperRow(
            "Weight", "${state.weightKg} kg", icon = Icons.Rounded.MonitorWeight,
            onMinus = { actions.setWeight(state.weightKg - 1) }, onPlus = { actions.setWeight(state.weightKg + 1) },
            canMinus = state.weightKg > 30, canPlus = state.weightKg < 200
        )
        SettingsDivider()
        StepperRow(
            "Age", "${state.age} years", icon = Icons.Rounded.Cake,
            onMinus = { actions.setAge(state.age - 1) }, onPlus = { actions.setAge(state.age + 1) },
            canMinus = state.age > 10, canPlus = state.age < 100
        )
        SettingsDivider()
        ChoiceRow(
            title = "Gender", icon = Icons.Rounded.Person,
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
                IconChip(Icons.AutoMirrored.Rounded.DirectionsWalk, color = LocalSpotlight.current.accentInk)
                Spacer(Modifier.width(12.dp))
                Text("Daily steps", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(formatCount(state.stepGoal), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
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
        StepperRow(
            "Sleep", compactDuration(state.sleepGoalMin), icon = Icons.Rounded.Bedtime,
            onMinus = { actions.setSleepGoal(state.sleepGoalMin - 30) },
            onPlus = { actions.setSleepGoal(state.sleepGoalMin + 30) },
            canMinus = state.sleepGoalMin > 6 * 60,
            canPlus = state.sleepGoalMin < 10 * 60
        )
    }
}

@Composable
private fun AppearanceCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Appearance") {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            SegmentedToggle(ThemeMode.entries.map { it to it.label }, state.themeMode, actions::setThemeMode)
        }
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
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text("Accent", style = MaterialTheme.typography.bodyLarge, color = ring, modifier = Modifier.weight(1f))
            Text(selected.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        // Five over four, centred, so nine swatches never leave a ragged edge.
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 5
        ) {
            accentChoices.forEach { accent ->
                val chosen = accent == selected
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .then(if (chosen) Modifier.border(3.dp, ring, CircleShape) else Modifier)
                        .padding(if (chosen) 6.dp else 3.dp)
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
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = if (accent == Accent.SYSTEM) Ink else bestOn(accent.color), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneRemindersCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Phone reminders") {
        SwitchRow("Bedtime", state.bedtimeReminder, actions::setBedtimeReminder, icon = Icons.Rounded.Bedtime)
        SettingsDivider()
        SwitchRow("Weekly recap", state.weeklyRecap, actions::setWeeklyRecap, icon = Icons.Rounded.BarChart)
        SettingsDivider()
        SwitchRow("Charge watch", state.chargeReminder, actions::setChargeReminder, icon = Icons.Rounded.BatteryAlert)
        if (state.notificationsBlocked && (state.bedtimeReminder || state.weeklyRecap || state.chargeReminder)) {
            SettingsDivider()
            ActionRow(
                title = "Allow notifications",
                subtitle = "Reminders are blocked",
                onClick = actions::allowNotifications,
                titleColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Rounded.NotificationsOff
            )
        }
    }
}

/** What Google Maps last sent, so a missing direction can be explained. */
@Composable
internal fun MapsDialog(status: MapsStatus?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Maps directions") },
        text = {
            Text(
                if (status == null) "Nothing from Google Maps yet. Start navigation, then go to your home screen."
                else "${status.result}\n\nTo the watch: ${status.lastSent ?: "nothing yet"}\n\nFrom Google Maps:\n${status.fields}",
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }
    )
}

@Composable
private fun NotificationsCard(state: SettingsState, actions: SettingsActions, onPickApps: () -> Unit, onOpenQuiet: () -> Unit) {
    SettingsCard("Notifications") {
        SwitchRow("Send to watch", state.forwardNotifications, actions::setForwardNotifications, icon = Icons.Rounded.Notifications)
        if (state.forwardNotifications && !state.notificationAccess) {
            SettingsDivider()
            ActionRow(
                title = "Allow notification access",
                onClick = actions::openNotificationAccess,
                titleColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Rounded.Key
            )
        }
        if (state.forwardNotifications) {
            SettingsDivider()
            ActionRow(
                title = "Apps",
                value = state.forwardedApps.size.let { if (it == 0) "None" else "$it" },
                onClick = onPickApps,
                icon = Icons.Rounded.Apps
            )
            if (MAPS_PACKAGE in state.forwardedApps) {
                var showMaps by rememberSaveable { mutableStateOf(false) }
                SettingsDivider()
                ActionRow(
                    title = "Maps directions",
                    subtitle = state.mapsStatus?.result ?: "Start navigation to test",
                    onClick = { showMaps = true },
                    icon = Icons.Rounded.Directions
                )
                if (showMaps) MapsDialog(state.mapsStatus, onDismiss = { showMaps = false })
            }
        }
        // Quiet hours also switch the watch itself to Do Not Disturb, so they are shown even when
        // notifications are not forwarded.
        SettingsDivider()
        val clock = clockFormat()
        ActionRow(
            "Quiet hours", onClick = onOpenQuiet, icon = Icons.Rounded.DoNotDisturbOn,
            value = if (state.quietHoursEnabled) {
                LocalTime.ofSecondOfDay(state.quietStartMin * 60L).format(clock) + "–" + LocalTime.ofSecondOfDay(state.quietEndMin * 60L).format(clock)
            } else "Off"
        )
    }
}

@Composable
private fun QuietHoursCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard(note = "Nothing reaches the watch, calls included.") {
        SwitchRow("Silence watch", state.quietHoursEnabled, actions::setQuietHoursEnabled, icon = Icons.Rounded.DoNotDisturbOn)
        AckNote(watchAck(state, WatchSetting.DND))
        if (state.quietHoursEnabled) {
            var picking by rememberSaveable { mutableStateOf<QuietEdge?>(null) }
            val clock = clockFormat()
            SettingsDivider()
            ActionRow(
                "Starts", onClick = { picking = QuietEdge.START }, icon = Icons.Rounded.Bedtime,
                value = LocalTime.ofSecondOfDay(state.quietStartMin * 60L).format(clock), showChevron = false
            )
            SettingsDivider()
            ActionRow(
                "Ends", onClick = { picking = QuietEdge.END }, icon = Icons.Rounded.WbSunny,
                value = LocalTime.ofSecondOfDay(state.quietEndMin * 60L).format(clock), showChevron = false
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
    SettingsCard(note = "Your city or rough location goes to Open-Meteo.") {
        SwitchRow("Show on watch", state.weatherEnabled, { on ->
            actions.setWeatherEnabled(on)
            if (on && state.weatherCity.isBlank()) sendWithLocation()
        }, icon = Icons.Rounded.WbSunny)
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
                    label = { Text("City") },
                    placeholder = { Text("Phone location") },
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
private fun HealthConnectCard(ui: HealthConnectUi, actions: SettingsActions) {
    SettingsCard(note = "Writes heart rate, steps and sleep. Never reads.") {
        if (!ui.available) {
            Text(
                "Health Connect isn't installed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            return@SettingsCard
        }
        SwitchRow("Sync", ui.enabled, actions::setHealthConnect, icon = Icons.Rounded.Sync)
        if (ui.enabled) {
            SettingsDivider()
            if (!ui.granted) {
                ActionRow(
                    "Allow access", onClick = actions::requestHealthAccess,
                    titleColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Key
                )
            } else {
                InfoRow("Last sync", healthSyncText(ui.lastSyncAt, clockFormat()), icon = Icons.Rounded.Schedule)
            }
        }
        if (ui.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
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
            value = state.healthSummary, icon = Icons.Rounded.HealthAndSafety
        )
        SettingsDivider()
        SwitchRow("Connect automatically", state.autoConnect, actions::setAutoConnect, icon = Icons.Rounded.BluetoothConnected)
        SettingsDivider()
        ChoiceRow(
            title = "Sync every",
            options = listOf(15 to "15 min", 30 to "30 min", 60 to "60 min"),
            selected = state.syncIntervalMin,
            onSelect = actions::setSyncInterval,
            icon = Icons.Rounded.Sync
        )
        SettingsDivider()
        ActionRow("Bluetooth log", onClick = actions::openBluetoothLog, icon = Icons.Rounded.BugReport)
        if (state.watchName != null) {
            SettingsDivider()
            ActionRow(
                "Forget watch", onClick = onForget,
                titleColor = MaterialTheme.colorScheme.error, showChevron = false,
                icon = Icons.Rounded.LinkOff, iconTint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun DataCard(actions: SettingsActions, onDelete: () -> Unit) {
    SettingsCard("Data") {
        ActionRow("Back up", onClick = actions::backup, icon = Icons.Rounded.Backup)
        SettingsDivider()
        ActionRow("Restore", onClick = actions::restore, icon = Icons.Rounded.Restore)
        SettingsDivider()
        ActionRow("Export CSV", onClick = actions::exportCsv, icon = Icons.Rounded.IosShare)
        SettingsDivider()
        ActionRow(
            "Delete all data", onClick = onDelete,
            titleColor = MaterialTheme.colorScheme.error, showChevron = false,
            icon = Icons.Rounded.DeleteOutline, iconTint = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun AboutCard(state: SettingsState) {
    SettingsCard("About") {
        InfoRow("App version", state.appVersion, icon = Icons.Rounded.Info)
        SettingsDivider()
        InfoRow("Watch firmware", state.firmware ?: "Not read yet", icon = Icons.Rounded.Memory)
    }
    Text(
        "Unofficial app. Not affiliated with Haylou.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 10.dp)
    )
}
