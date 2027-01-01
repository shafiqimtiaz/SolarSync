package com.solarsync.app.settings

import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.domain.MapsStatus
import com.solarsync.app.domain.toLocalDateOrNull
import com.solarsync.app.ui.theme.Accent
import com.solarsync.app.ui.theme.ThemeMode
import android.content.Context
import com.solarsync.app.domain.SLEEP_GOAL_MIN
import android.content.SharedPreferences
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.Gender
import com.solarsync.app.ble.Ls05Protocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The settings that are pushed to the watch (user info, display format, HR monitoring). */
data class WatchSettings(
    val heightCm: Int,
    val weightKg: Int,
    val age: Int,
    val gender: Gender,
    val stepGoal: Int,
    val metric: Boolean,
    val is24h: Boolean,
    val liftWrist: Boolean,
    val screenTimeoutSec: Int,
    val hrMonitoring: Boolean,
    /** Heart-rate alert thresholds in bpm; 0 means off. */
    val hrHighAlert: Int,
    val hrLowAlert: Int,
    /** The watch buzzes when the phone disconnects. */
    val lostWarning: Boolean
)

/** LS05-1 sit-too-long reminder; times are minutes after midnight. */
data class SedentaryReminder(
    val enabled: Boolean,
    val intervalMin: Int,
    val startMin: Int,
    val endMin: Int,
    val skipLunch: Boolean
)

private const val HEALTH_CONNECT_ENABLED = "health_connect_enabled"
private const val HEALTH_LAST_SYNC_AT = "health_last_sync_at"
private const val SLEEP_TAGS_KEY = "sleep_tags"

/** "2026-12-13|Late coffee" entries back to tags per date; anything unreadable is dropped. */
internal fun decodeSleepTags(entries: Set<String>): Map<java.time.LocalDate, Set<String>> =
    entries.mapNotNull { e ->
        val date = e.substringBefore('|').toLocalDateOrNull()
        val tag = e.substringAfter('|', "")
        if (date == null || tag.isEmpty()) null else date to tag
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }

/** Settings kept in SharedPreferences (written with apply(), never commit()). The files are preloaded in SolarSyncApp. */
@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Secrets live in their own file, which backups leave out (res/xml/data_extraction_rules.xml).
    // A value saved by an older version in the settings file is moved here once.
    private val secrets: SharedPreferences =
        context.getSharedPreferences(SECRETS_PREFS_NAME, Context.MODE_PRIVATE).also { secrets ->
            if (prefs.contains(WEBHOOK_HEADER_VALUE)) {
                if (!secrets.contains(WEBHOOK_HEADER_VALUE)) {
                    secrets.edit().putString(WEBHOOK_HEADER_VALUE, prefs.getString(WEBHOOK_HEADER_VALUE, "")).apply()
                }
                prefs.edit().remove(WEBHOOK_HEADER_VALUE).apply()
            }
        }

    private val _heightCm = MutableStateFlow(prefs.getInt(HEIGHT_CM, 170))
    val heightCm: StateFlow<Int> = _heightCm.asStateFlow()
    fun setHeightCm(v: Int) = put(_heightCm, v) { putInt(HEIGHT_CM, v) }

    private val _weightKg = MutableStateFlow(prefs.getInt(WEIGHT_KG, 70))
    val weightKg: StateFlow<Int> = _weightKg.asStateFlow()
    fun setWeightKg(v: Int) = put(_weightKg, v) { putInt(WEIGHT_KG, v) }

    private val _age = MutableStateFlow(prefs.getInt(AGE, 30))
    val age: StateFlow<Int> = _age.asStateFlow()
    fun setAge(v: Int) = put(_age, v) { putInt(AGE, v) }

    private val _gender = MutableStateFlow(
        runCatching { Gender.valueOf(prefs.getString(GENDER, null) ?: "") }.getOrDefault(Gender.MALE)
    )
    val gender: StateFlow<Gender> = _gender.asStateFlow()
    fun setGender(v: Gender) = put(_gender, v) { putString(GENDER, v.name) }

    // Never 0 or negative, whatever is in the preferences file: goals are divisors all over the UI.
    private val _stepGoal = MutableStateFlow(prefs.getInt(STEP_GOAL, 8000).coerceIn(MIN_STEP_GOAL, MAX_STEP_GOAL))
    val stepGoal: StateFlow<Int> = _stepGoal.asStateFlow()
    fun setStepGoal(v: Int) = v.coerceIn(MIN_STEP_GOAL, MAX_STEP_GOAL).let { goal -> put(_stepGoal, goal) { putInt(STEP_GOAL, goal) } }

    /** Minutes asleep a night, 6 to 10 hours; behind the sleep streak, sleep debt and the suggested bedtime. */
    private val _sleepGoalMin = MutableStateFlow(prefs.getInt(SLEEP_GOAL, SLEEP_GOAL_MIN).coerceIn(MIN_SLEEP_GOAL, MAX_SLEEP_GOAL))
    val sleepGoalMin: StateFlow<Int> = _sleepGoalMin.asStateFlow()
    fun setSleepGoalMin(v: Int) = v.coerceIn(MIN_SLEEP_GOAL, MAX_SLEEP_GOAL).let { goal -> put(_sleepGoalMin, goal) { putInt(SLEEP_GOAL, goal) } }

    private val _metric = MutableStateFlow(prefs.getBoolean(METRIC, true))
    val metric: StateFlow<Boolean> = _metric.asStateFlow()
    fun setMetric(v: Boolean) = put(_metric, v) { putBoolean(METRIC, v) }

    private val _is24h = MutableStateFlow(prefs.getBoolean(IS_24H, true))
    val is24h: StateFlow<Boolean> = _is24h.asStateFlow()
    fun setIs24h(v: Boolean) = put(_is24h, v) { putBoolean(IS_24H, v) }

    private val _themeMode = MutableStateFlow(ThemeMode.from(prefs.getString(THEME_MODE, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    fun setThemeMode(v: ThemeMode) = put(_themeMode, v) { putString(THEME_MODE, v.name) }

    // Anyone who had the old "Wallpaper colours" switch on starts on the System accent.
    private val _accent = MutableStateFlow(
        prefs.getString(ACCENT, null)?.let(Accent::from)
            ?: if (prefs.getBoolean(USE_WALLPAPER_COLORS, false)) Accent.SYSTEM else Accent.SUN
    )
    val accent: StateFlow<Accent> = _accent.asStateFlow()
    fun setAccent(v: Accent) = put(_accent, v) { putString(ACCENT, v.name) }

    /** Order and visibility of the cards on Today, as [com.solarsync.app.domain.TodayLayout.encode] writes it. */
    private val _todayLayout = MutableStateFlow(prefs.getString(TODAY_LAYOUT, null) ?: "")
    val todayLayout: StateFlow<String> = _todayLayout.asStateFlow()
    fun setTodayLayout(v: String) = put(_todayLayout, v) { putString(TODAY_LAYOUT, v) }

    private val _liftWrist = MutableStateFlow(prefs.getBoolean(LIFT_WRIST, true))
    val liftWrist: StateFlow<Boolean> = _liftWrist.asStateFlow()
    fun setLiftWrist(v: Boolean) = put(_liftWrist, v) { putBoolean(LIFT_WRIST, v) }

    private val _screenTimeoutSec = MutableStateFlow(prefs.getInt(SCREEN_TIMEOUT_SEC, 5))
    val screenTimeoutSec: StateFlow<Int> = _screenTimeoutSec.asStateFlow()
    fun setScreenTimeoutSec(v: Int) = put(_screenTimeoutSec, v) { putInt(SCREEN_TIMEOUT_SEC, v) }

    private val _hrMonitoring = MutableStateFlow(prefs.getBoolean(HR_MONITORING, true))
    val hrMonitoring: StateFlow<Boolean> = _hrMonitoring.asStateFlow()
    fun setHrMonitoring(v: Boolean) = put(_hrMonitoring, v) { putBoolean(HR_MONITORING, v) }

    private val _hrHighAlert = MutableStateFlow(prefs.getInt(HR_HIGH_ALERT, 0))
    val hrHighAlert: StateFlow<Int> = _hrHighAlert.asStateFlow()
    fun setHrHighAlert(v: Int) = put(_hrHighAlert, v) { putInt(HR_HIGH_ALERT, v) }

    private val _hrLowAlert = MutableStateFlow(prefs.getInt(HR_LOW_ALERT, 0))
    val hrLowAlert: StateFlow<Int> = _hrLowAlert.asStateFlow()
    fun setHrLowAlert(v: Int) = put(_hrLowAlert, v) { putInt(HR_LOW_ALERT, v) }

    private val _lostWarning = MutableStateFlow(prefs.getBoolean(LOST_WARNING, false))
    val lostWarning: StateFlow<Boolean> = _lostWarning.asStateFlow()
    fun setLostWarning(v: Boolean) = put(_lostWarning, v) { putBoolean(LOST_WARNING, v) }

    // ---- Phone reminders ----

    private val _bedtimeReminder = MutableStateFlow(prefs.getBoolean(BEDTIME_REMINDER, true))
    val bedtimeReminder: StateFlow<Boolean> = _bedtimeReminder.asStateFlow()
    fun setBedtimeReminder(v: Boolean) = put(_bedtimeReminder, v) { putBoolean(BEDTIME_REMINDER, v) }

    private val _weeklyRecap = MutableStateFlow(prefs.getBoolean(WEEKLY_RECAP, true))
    val weeklyRecap: StateFlow<Boolean> = _weeklyRecap.asStateFlow()
    fun setWeeklyRecap(v: Boolean) = put(_weeklyRecap, v) { putBoolean(WEEKLY_RECAP, v) }

    private val _chargeReminder = MutableStateFlow(prefs.getBoolean(CHARGE_REMINDER, true))
    val chargeReminder: StateFlow<Boolean> = _chargeReminder.asStateFlow()
    fun setChargeReminder(v: Boolean) = put(_chargeReminder, v) { putBoolean(CHARGE_REMINDER, v) }

    /** During a GPS workout the watch buzzes with pace and heart rate after every kilometre. */
    private val _kmAlert = MutableStateFlow(prefs.getBoolean(KM_ALERT, true))
    val kmAlert: StateFlow<Boolean> = _kmAlert.asStateFlow()
    fun setKmAlert(v: Boolean) = put(_kmAlert, v) { putBoolean(KM_ALERT, v) }

    /** The day each reminder last fired (yyyy-MM-dd), so each fires at most once a day. */
    fun lastFired(kind: String): String? = prefs.getString(LAST_FIRED_PREFIX + kind, null)
    fun markFired(kind: String, day: String) = prefs.edit().putString(LAST_FIRED_PREFIX + kind, day).apply()

    /** Start times of step-heavy hours the user said were not walks. */
    private val _dismissedWalks = MutableStateFlow(
        prefs.getStringSet(DISMISSED_WALKS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    )
    val dismissedWalks: StateFlow<Set<Long>> = _dismissedWalks.asStateFlow()
    fun undismissWalk(startMs: Long) {
        val keep = _dismissedWalks.value - startMs
        prefs.edit().putStringSet(DISMISSED_WALKS, keep.map { it.toString() }.toSet()).apply()
        _dismissedWalks.value = keep
    }

    fun dismissWalk(startMs: Long) {
        // Keep two weeks; older hours are past the list anyway.
        val keep = (_dismissedWalks.value + startMs).filter { it > System.currentTimeMillis() - 14 * DAY_MS }.toSet()
        prefs.edit().putStringSet(DISMISSED_WALKS, keep.map { it.toString() }.toSet()).apply()
        _dismissedWalks.value = keep
    }

    private val _sedentary = MutableStateFlow(
        SedentaryReminder(
            // The phone's old move reminder became this one; keep it on for anyone who had that switched on.
            enabled = prefs.getBoolean(SEDENTARY_ENABLED, prefs.getBoolean(INACTIVITY_REMINDER, false)),
            intervalMin = prefs.getInt(SEDENTARY_INTERVAL_MIN, 60),
            startMin = prefs.getInt(SEDENTARY_START_MIN, 9 * 60).coerceIn(0, MINUTES_PER_DAY - 1),
            endMin = prefs.getInt(SEDENTARY_END_MIN, 18 * 60).coerceIn(0, MINUTES_PER_DAY - 1),
            skipLunch = prefs.getBoolean(SEDENTARY_SKIP_LUNCH, true)
        )
    )
    val sedentary: StateFlow<SedentaryReminder> = _sedentary.asStateFlow()
    fun setSedentaryEnabled(v: Boolean) { prefs.edit().putBoolean(SEDENTARY_ENABLED, v).apply(); _sedentary.value = _sedentary.value.copy(enabled = v) }
    fun setSedentaryIntervalMin(v: Int) { prefs.edit().putInt(SEDENTARY_INTERVAL_MIN, v).apply(); _sedentary.value = _sedentary.value.copy(intervalMin = v) }
    fun setSedentaryStartMin(v: Int) = v.coerceIn(0, MINUTES_PER_DAY - 1).let { min ->
        prefs.edit().putInt(SEDENTARY_START_MIN, min).apply(); _sedentary.value = _sedentary.value.copy(startMin = min)
    }
    fun setSedentaryEndMin(v: Int) = v.coerceIn(0, MINUTES_PER_DAY - 1).let { min ->
        prefs.edit().putInt(SEDENTARY_END_MIN, min).apply(); _sedentary.value = _sedentary.value.copy(endMin = min)
    }
    fun setSedentarySkipLunch(v: Boolean) { prefs.edit().putBoolean(SEDENTARY_SKIP_LUNCH, v).apply(); _sedentary.value = _sedentary.value.copy(skipLunch = v) }

    private val _autoConnect = MutableStateFlow(prefs.getBoolean(AUTO_CONNECT, true))
    val autoConnect: StateFlow<Boolean> = _autoConnect.asStateFlow()
    fun setAutoConnect(v: Boolean) = put(_autoConnect, v) { putBoolean(AUTO_CONNECT, v) }

    private val _syncIntervalMin = MutableStateFlow(prefs.getInt(SYNC_INTERVAL_MIN, 30))
    val syncIntervalMin: StateFlow<Int> = _syncIntervalMin.asStateFlow()
    fun setSyncIntervalMin(v: Int) = put(_syncIntervalMin, v) { putInt(SYNC_INTERVAL_MIN, v) }

    private val _forwardNotifications = MutableStateFlow(prefs.getBoolean(FORWARD_NOTIFICATIONS, false))
    val forwardNotifications: StateFlow<Boolean> = _forwardNotifications.asStateFlow()
    fun setForwardNotifications(v: Boolean) = put(_forwardNotifications, v) { putBoolean(FORWARD_NOTIFICATIONS, v) }

    private val _quietHoursEnabled = MutableStateFlow(prefs.getBoolean(QUIET_HOURS_ENABLED, false))
    val quietHoursEnabled: StateFlow<Boolean> = _quietHoursEnabled.asStateFlow()
    fun setQuietHoursEnabled(v: Boolean) = put(_quietHoursEnabled, v) { putBoolean(QUIET_HOURS_ENABLED, v) }

    private val _quietStartMin = MutableStateFlow(prefs.getInt(QUIET_START_MIN, DEFAULT_QUIET_START_MIN).coerceIn(0, MINUTES_PER_DAY - 1))
    /** Start of the quiet hours, in minutes after midnight. */
    val quietStartMin: StateFlow<Int> = _quietStartMin.asStateFlow()
    fun setQuietStartMin(v: Int) = v.coerceIn(0, MINUTES_PER_DAY - 1).let { min -> put(_quietStartMin, min) { putInt(QUIET_START_MIN, min) } }

    private val _quietEndMin = MutableStateFlow(prefs.getInt(QUIET_END_MIN, DEFAULT_QUIET_END_MIN).coerceIn(0, MINUTES_PER_DAY - 1))
    /** End of the quiet hours, in minutes after midnight. May be earlier than the start (the window crosses midnight). */
    val quietEndMin: StateFlow<Int> = _quietEndMin.asStateFlow()
    fun setQuietEndMin(v: Int) = v.coerceIn(0, MINUTES_PER_DAY - 1).let { min -> put(_quietEndMin, min) { putInt(QUIET_END_MIN, min) } }

    private val _watchLanguage = MutableStateFlow(prefs.getInt(WATCH_LANGUAGE, 0).takeIf { it > 0 })
    /** LS05-1 language id the user picked; null means nothing is ever sent. */
    val watchLanguage: StateFlow<Int?> = _watchLanguage.asStateFlow()
    fun setWatchLanguage(v: Int?) = put(_watchLanguage, v) { if (v == null) remove(WATCH_LANGUAGE) else putInt(WATCH_LANGUAGE, v) }

    private val _alarms = MutableStateFlow(List(ALARM_SLOTS) { loadAlarm(it + 1) })
    /** The three LS05-1 alarm slots as the phone has them. The watch cannot be read back, so this is the source of truth. */
    val alarms: StateFlow<List<AlarmSlot>> = _alarms.asStateFlow()

    /** Only "every day" (0x7f) is confirmed on the watch, so every alarm repeats daily. */
    fun setAlarm(slot: AlarmSlot) {
        val alarm = slot.copy(repeatMask = Ls05Protocol.ALARM_EVERY_DAY)
        prefs.edit().apply {
            putBoolean(alarmKey(alarm.slot, "enabled"), alarm.enabled)
            putInt(alarmKey(alarm.slot, "hour"), alarm.hour)
            putInt(alarmKey(alarm.slot, "minute"), alarm.minute)
            putInt(alarmKey(alarm.slot, "repeat"), alarm.repeatMask)
        }.apply()
        _alarms.value = _alarms.value.map { if (it.slot == alarm.slot) alarm else it }
    }

    /** False until the user has saved this slot once; an untouched slot is not sent, so alarms set elsewhere survive. */
    fun isAlarmSaved(slot: Int): Boolean = prefs.contains(alarmKey(slot, "enabled"))

    private fun alarmKey(slot: Int, field: String) = "alarm_${slot}_$field"

    private fun loadAlarm(slot: Int) = AlarmSlot(
        slot = slot,
        repeatMask = Ls05Protocol.ALARM_EVERY_DAY,
        hour = prefs.getInt(alarmKey(slot, "hour"), 7).coerceIn(0, 23),
        minute = prefs.getInt(alarmKey(slot, "minute"), 0).coerceIn(0, 59),
        enabled = prefs.getBoolean(alarmKey(slot, "enabled"), false)
    )

    private val _forwardedApps = MutableStateFlow(prefs.getStringSet(FORWARDED_APPS, emptySet())?.toSet() ?: emptySet())
    val forwardedApps: StateFlow<Set<String>> = _forwardedApps.asStateFlow()
    fun setForwardedApps(v: Set<String>) = put(_forwardedApps, v.toSet()) { putStringSet(FORWARDED_APPS, v.toSet()) }

    /** Kept in memory only: it holds where the user is going. Null until Maps navigates. */
    val mapsStatus = MutableStateFlow<MapsStatus?>(null)

    private val _weatherEnabled = MutableStateFlow(prefs.getBoolean(WEATHER_ENABLED, true))
    val weatherEnabled: StateFlow<Boolean> = _weatherEnabled.asStateFlow()
    fun setWeatherEnabled(v: Boolean) = put(_weatherEnabled, v) { putBoolean(WEATHER_ENABLED, v) }

    private val _weatherCity = MutableStateFlow(prefs.getString(WEATHER_CITY, "") ?: "")
    val weatherCity: StateFlow<String> = _weatherCity.asStateFlow()
    fun setWeatherCity(v: String) = put(_weatherCity, v) { putString(WEATHER_CITY, v) }

    private val _webhookUrl = MutableStateFlow(prefs.getString(WEBHOOK_URL, "") ?: "")
    /** HTTPS address that rules and macros call. Empty means no webhook. */
    val webhookUrl: StateFlow<String> = _webhookUrl.asStateFlow()
    fun setWebhookUrl(v: String) = put(_webhookUrl, v.trim()) { putString(WEBHOOK_URL, v.trim()) }

    private val _webhookHeaderName = MutableStateFlow(prefs.getString(WEBHOOK_HEADER_NAME, "") ?: "")
    /** Optional request header, e.g. "Authorization". */
    val webhookHeaderName: StateFlow<String> = _webhookHeaderName.asStateFlow()
    fun setWebhookHeaderName(v: String) = put(_webhookHeaderName, v.trim()) { putString(WEBHOOK_HEADER_NAME, v.trim()) }

    private val _webhookHeaderValue = MutableStateFlow(secrets.getString(WEBHOOK_HEADER_VALUE, "") ?: "")
    /** Optional header value, e.g. "Bearer abc123". */
    val webhookHeaderValue: StateFlow<String> = _webhookHeaderValue.asStateFlow()
    fun setWebhookHeaderValue(v: String) {
        secrets.edit().putString(WEBHOOK_HEADER_VALUE, v.trim()).apply()
        _webhookHeaderValue.value = v.trim()
    }

    private val _macroEnabled = MutableStateFlow(prefs.getBoolean(MACRO_ENABLED, false))
    /** When no media plays, the watch music buttons run the macro actions instead of media keys. */
    val macroEnabled: StateFlow<Boolean> = _macroEnabled.asStateFlow()
    fun setMacroEnabled(v: Boolean) = put(_macroEnabled, v) { putBoolean(MACRO_ENABLED, v) }

    // Stored by enum name; "NONE" is the safe default for every button.
    private val _macroPlayPause = MutableStateFlow(prefs.getString(MACRO_PLAY_PAUSE, null) ?: "NONE")
    val macroPlayPause: StateFlow<String> = _macroPlayPause.asStateFlow()
    fun setMacroPlayPause(v: String) = put(_macroPlayPause, v) { putString(MACRO_PLAY_PAUSE, v) }

    private val _macroNext = MutableStateFlow(prefs.getString(MACRO_NEXT, null) ?: "NONE")
    val macroNext: StateFlow<String> = _macroNext.asStateFlow()
    fun setMacroNext(v: String) = put(_macroNext, v) { putString(MACRO_NEXT, v) }

    private val _macroPrevious = MutableStateFlow(prefs.getString(MACRO_PREVIOUS, null) ?: "NONE")
    val macroPrevious: StateFlow<String> = _macroPrevious.asStateFlow()
    fun setMacroPrevious(v: String) = put(_macroPrevious, v) { putString(MACRO_PREVIOUS, v) }

    private val _healthConnectEnabled = MutableStateFlow(prefs.getBoolean(HEALTH_CONNECT_ENABLED, false))
    val healthConnectEnabled: StateFlow<Boolean> = _healthConnectEnabled.asStateFlow()
    fun setHealthConnectEnabled(v: Boolean) = put(_healthConnectEnabled, v) { putBoolean(HEALTH_CONNECT_ENABLED, v) }

    private val _healthLastSyncAt = MutableStateFlow(prefs.getLong(HEALTH_LAST_SYNC_AT, 0L))
    val healthLastSyncAt: StateFlow<Long> = _healthLastSyncAt.asStateFlow()
    fun setHealthLastSyncAt(v: Long) = put(_healthLastSyncAt, v) { putLong(HEALTH_LAST_SYNC_AT, v) }

    private val _lastSyncMs = MutableStateFlow(prefs.getLong(LAST_SYNC_MS, 0L))
    /** When watch data last arrived (0 = never). */
    val lastSyncMs: StateFlow<Long> = _lastSyncMs.asStateFlow()
    fun setLastSyncMs(v: Long) = put(_lastSyncMs, v) { putLong(LAST_SYNC_MS, v) }

    private val _watchSettings = MutableStateFlow(snapshot())

    /** Everything that is pushed to the watch; emits on any change. */
    val watchSettings: StateFlow<WatchSettings> = _watchSettings.asStateFlow()

    private fun snapshot() = WatchSettings(
        _heightCm.value, _weightKg.value, _age.value, _gender.value, _stepGoal.value,
        _metric.value, _is24h.value, _liftWrist.value, _screenTimeoutSec.value, _hrMonitoring.value,
        _hrHighAlert.value, _hrLowAlert.value, _lostWarning.value
    )

    private val _sleepTags = MutableStateFlow(decodeSleepTags(prefs.getStringSet(SLEEP_TAGS_KEY, emptySet()).orEmpty()))
    /** Tags the user put on nights, keyed by the night's wake date. */
    val sleepTags: StateFlow<Map<java.time.LocalDate, Set<String>>> = _sleepTags.asStateFlow()

    /** Adds [tag] to the night ending on [date], or takes it off if it is there. Not sent to the watch. */
    fun toggleSleepTag(date: java.time.LocalDate, tag: String) {
        val current = _sleepTags.value[date].orEmpty()
        val updated = _sleepTags.value.toMutableMap().apply {
            val next = if (tag in current) current - tag else current + tag
            if (next.isEmpty()) remove(date) else put(date, next)
        }
        prefs.edit().putStringSet(SLEEP_TAGS_KEY, updated.flatMap { (d, tags) -> tags.map { "$d|$it" } }.toSet()).apply()
        _sleepTags.value = updated
    }

    private fun <T> put(flow: MutableStateFlow<T>, value: T, write: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(write).apply()
        flow.value = value
        _watchSettings.value = snapshot()
    }

    private companion object {
        const val MIN_STEP_GOAL = 500
        const val MAX_STEP_GOAL = 100_000
        const val ALARM_SLOTS = 3
        const val MINUTES_PER_DAY = 24 * 60
        const val DEFAULT_QUIET_START_MIN = 22 * 60
        const val DEFAULT_QUIET_END_MIN = 7 * 60
        const val PREFS_NAME = "solarsync_settings"
        const val SECRETS_PREFS_NAME = "solarsync_secrets"
        const val HEIGHT_CM = "height_cm"
        const val WEIGHT_KG = "weight_kg"
        const val AGE = "age"
        const val GENDER = "gender"
        const val STEP_GOAL = "step_goal"
        const val SLEEP_GOAL = "sleep_goal_min"
        const val MIN_SLEEP_GOAL = 6 * 60
        const val MAX_SLEEP_GOAL = 10 * 60
        const val METRIC = "metric"
        const val IS_24H = "is_24h"
        const val TODAY_LAYOUT = "today_layout"
        const val USE_WALLPAPER_COLORS = "use_wallpaper_colors"
        const val THEME_MODE = "theme_mode"
        const val ACCENT = "accent"
        const val LIFT_WRIST = "lift_wrist"
        const val SCREEN_TIMEOUT_SEC = "screen_timeout_sec"
        const val KM_ALERT = "km_alert"
        const val HR_MONITORING = "hr_monitoring"
        const val HR_HIGH_ALERT = "hr_high_alert"
        const val HR_LOW_ALERT = "hr_low_alert"
        const val LOST_WARNING = "lost_warning"
        const val BEDTIME_REMINDER = "bedtime_reminder"
        const val WEEKLY_RECAP = "weekly_recap"
        const val CHARGE_REMINDER = "charge_reminder"
        const val LAST_FIRED_PREFIX = "last_fired_"
        const val DISMISSED_WALKS = "dismissed_walks"
        const val SEDENTARY_ENABLED = "sedentary_enabled"
        const val SEDENTARY_INTERVAL_MIN = "sedentary_interval_min"
        const val SEDENTARY_START_MIN = "sedentary_start_min"
        const val SEDENTARY_END_MIN = "sedentary_end_min"
        const val SEDENTARY_SKIP_LUNCH = "sedentary_skip_lunch"
        const val AUTO_CONNECT = "auto_connect"
        const val SYNC_INTERVAL_MIN = "sync_interval_min"
        const val FORWARD_NOTIFICATIONS = "forward_notifications"
        const val FORWARDED_APPS = "forwarded_apps"
        const val QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        const val QUIET_START_MIN = "quiet_start_min"
        const val QUIET_END_MIN = "quiet_end_min"
        const val WATCH_LANGUAGE = "watch_language"
        const val INACTIVITY_REMINDER = "inactivity_reminder"
        const val WEATHER_ENABLED = "weather_enabled"
        const val WEATHER_CITY = "weather_city"
        const val LAST_SYNC_MS = "last_sync_ms"
        const val WEBHOOK_URL = "webhook_url"
        const val WEBHOOK_HEADER_NAME = "webhook_header_name"
        const val WEBHOOK_HEADER_VALUE = "webhook_header_value"
        const val MACRO_ENABLED = "macro_enabled"
        const val MACRO_PLAY_PAUSE = "macro_play_pause"
        const val MACRO_NEXT = "macro_next"
        const val MACRO_PREVIOUS = "macro_previous"
    }
}
