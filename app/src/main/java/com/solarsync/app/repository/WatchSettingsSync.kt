package com.solarsync.app.repository

import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.BindCode
import com.solarsync.app.ble.HaylouConnectionManager
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.WatchModel
import com.solarsync.app.settings.SettingsRepository
import com.solarsync.app.settings.WatchSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/** Keeps the watch's profile, display, alarms, sit-too-long reminder and Do Not Disturb in step with the phone's settings. */
@OptIn(FlowPreview::class)
class WatchSettingsSync(
    private val connectionManager: HaylouConnectionManager,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val isConnected: Flow<Boolean>
) {
    fun start() {
        val bound = connectionManager.bindState
            .map { it == BindCode.ALREADY_BOUND || it == BindCode.CONFIRMED }
            .distinctUntilChanged()

        // Push profile/display/HR settings on connect (LS05-1: once bound) and whenever one changes.
        scope.launch {
            combine(isConnected, bound, settings.watchSettings.debounce(SETTINGS_DEBOUNCE_MS), settings.watchLanguage) { c, b, w, language ->
                if (c && (b || connectionManager.watchModel.value != WatchModel.LS05_1)) w to language else null
            }.collectLatest { pending -> if (pending != null) pushSettings(pending.first, pending.second) }
        }

        // LS05-1 alarms: sent once the bind is accepted on each connection, and again on every change.
        scope.launch {
            combine(isConnected, bound, settings.alarms.debounce(SETTINGS_DEBOUNCE_MS)) { c, b, alarms -> (c && b) to alarms }
                .collectLatest { (ready, alarms) -> if (ready) pushAlarms(alarms) }
        }
        // LS05-1 sit-too-long reminder and watch Do Not Disturb (the phone's quiet hours).
        scope.launch {
            combine(isConnected, bound, settings.sedentary) { c, b, r -> if (c && b) r else null }
                .collectLatest { r ->
                    if (r != null) {
                        connectionManager.setSedentaryReminder(
                            r.enabled, r.intervalMin, r.startMin / 60, r.startMin % 60, r.endMin / 60, r.endMin % 60, r.skipLunch
                        )
                    }
                }
        }
        scope.launch {
            combine(isConnected, bound, settings.quietHoursEnabled, settings.quietStartMin, settings.quietEndMin) { c, b, on, start, end ->
                if (c && b) Triple(on, start, end) else null
            }.collectLatest { q ->
                if (q != null) connectionManager.setWatchDoNotDisturb(q.first, q.second / 60, q.second % 60, q.third / 60, q.third % 60)
            }
        }
    }

    private fun pushSettings(w: WatchSettings, chosenLanguage: Int?) {
        val languageId = chosenLanguage ?: Ls05Protocol.languageIdFor(Locale.getDefault().language)
        connectionManager.setUserInfo(
            w.heightCm, w.weightKg, w.screenTimeoutSec, w.stepGoal, w.liftWrist, w.age, w.gender, languageId, w.metric,
            hrHigh = if (w.hrHighAlert > 0) w.hrHighAlert else 255, hrLow = w.hrLowAlert, lostWarning = w.lostWarning
        )
        connectionManager.setDisplayFormat(w.metric, w.is24h)
        connectionManager.setHeartRateMonitoring(w.hrMonitoring)
    }

    private fun pushAlarms(alarms: List<AlarmSlot>) {
        alarms.filter { settings.isAlarmSaved(it.slot) }.forEach { alarm ->
            if (alarm.enabled && alarm.repeatMask != 0) connectionManager.setAlarm(alarm) else connectionManager.disableAlarm(alarm.slot)
        }
    }

    private companion object {
        const val SETTINGS_DEBOUNCE_MS = 500L
    }
}
