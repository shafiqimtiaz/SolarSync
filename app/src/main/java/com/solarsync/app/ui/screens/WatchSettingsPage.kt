package com.solarsync.app.ui.screens

import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.clockFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.solarsync.app.ble.AckState
import com.solarsync.app.ble.WatchSetting
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ble.Ls05Language
import com.solarsync.app.ui.components.*
import java.time.LocalTime

internal fun watchAck(state: SettingsState, setting: WatchSetting): AckState? =
    if (state.watchIsLs05 && state.watchConnected) state.watchAcks[setting] else null

@Composable
internal fun WatchDisplayCard(state: SettingsState, actions: SettingsActions, onPickLanguage: () -> Unit) {
    SettingsCard(
        "Display",
        trailing = if (state.watchIsLs05) ({ WatchSyncPill(state.watchConnected, state.watchAcks) }) else null
    ) {
        SwitchRow("24-hour time", state.is24h, actions::setIs24h, icon = Icons.Rounded.Schedule)
        AckNote(watchAck(state, WatchSetting.DISPLAY))
        SettingsDivider()
        ActionRow(
            "Language", onClick = onPickLanguage,
            value = Ls05Language.NAMES.firstOrNull { it.first == state.watchLanguage }?.second ?: "Phone's",
            icon = Icons.Rounded.Language
        )
        SettingsDivider()
        SwitchRow("Raise to wake", state.liftWrist, actions::setLiftWrist, icon = Icons.Rounded.FrontHand)
        SettingsDivider()
        ChoiceRow(
            title = "Screen on time", icon = Icons.Rounded.Timer,
            options = listOf(5 to "5 s", 10 to "10 s", 15 to "15 s"),
            selected = state.screenTimeoutSec,
            onSelect = actions::setScreenTimeout
        )
        AckNote(watchAck(state, WatchSetting.PROFILE))
    }
}

@Composable
internal fun WatchHeartCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Heart rate") {
        SwitchRow(
            "Continuous monitoring", state.hrMonitoring, actions::setHrMonitoring, icon = Icons.Rounded.MonitorHeart
        )
        AckNote(watchAck(state, WatchSetting.HEART_RATE))
        SettingsDivider()
        StepperRow(
            "Alert above",
            if (state.hrHighAlert > 0) "${state.hrHighAlert} bpm" else "Off",
            onMinus = { actions.setHrHighAlert(if (state.hrHighAlert <= 105) 0 else state.hrHighAlert - 5) },
            onPlus = { actions.setHrHighAlert(if (state.hrHighAlert == 0) 150 else minOf(220, state.hrHighAlert + 5)) },
            icon = Icons.Rounded.ArrowUpward,
            canPlus = state.hrHighAlert < 220
        )
        SettingsDivider()
        StepperRow(
            "Alert below",
            if (state.hrLowAlert > 0) "${state.hrLowAlert} bpm" else "Off",
            onMinus = { actions.setHrLowAlert(if (state.hrLowAlert <= 45) 0 else state.hrLowAlert - 5) },
            onPlus = { actions.setHrLowAlert(if (state.hrLowAlert == 0) 50 else minOf(100, state.hrLowAlert + 5)) },
            icon = Icons.Rounded.ArrowDownward,
            canPlus = state.hrLowAlert < 100
        )
        AckNote(watchAck(state, WatchSetting.PROFILE))
    }
}

@Composable
internal fun WatchRemindersCard(state: SettingsState, actions: SettingsActions) {
    SettingsCard("Alerts") {
        SedentaryRows(state, actions)
        AckNote(watchAck(state, WatchSetting.SEDENTARY), "Not confirmed. This phone reminds you instead.")
        SettingsDivider()
        SwitchRow("Phone disconnected", state.lostWarning, actions::setLostWarning, icon = Icons.Rounded.BluetoothDisabled)
        AckNote(watchAck(state, WatchSetting.PROFILE))
    }
}

/** Header pill: whether the watch answered the settings sent on this connection. */
@Composable
internal fun WatchSyncPill(connected: Boolean, acks: Map<WatchSetting, AckState>) {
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
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

/** Shown under a group of rows when the watch did not echo what was sent for them. */
@Composable
internal fun AckNote(state: AckState?, text: String = "Not confirmed by the watch.") {
    if (state != AckState.NO_REPLY) return
    Text(
        text,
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
    SwitchRow("Move reminder", state.sedentaryEnabled, actions::setSedentaryEnabled, icon = Icons.AutoMirrored.Rounded.DirectionsWalk)
    if (state.sedentaryEnabled) {
        SettingsDivider()
        ChoiceRow(
            title = "Every", icon = Icons.Rounded.Repeat,
            options = listOf(30 to "30 min", 45 to "45 min", 60 to "1 h", 90 to "1.5 h"),
            selected = state.sedentaryIntervalMin,
            onSelect = actions::setSedentaryInterval
        )
        SettingsDivider()
        ActionRow(
            "Active from", onClick = { picking = QuietEdge.START },
            value = LocalTime.ofSecondOfDay(state.sedentaryStartMin * 60L).format(clock), showChevron = false, icon = Icons.Rounded.WbSunny
        )
        SettingsDivider()
        ActionRow(
            "Active until", onClick = { picking = QuietEdge.END },
            value = LocalTime.ofSecondOfDay(state.sedentaryEndMin * 60L).format(clock), showChevron = false, icon = Icons.Rounded.Bedtime
        )
        SettingsDivider()
        SwitchRow("Skip lunch", state.sedentarySkipLunch, actions::setSedentarySkipLunch, icon = Icons.Rounded.Restaurant)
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
internal fun LanguageDialog(selected: Int?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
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
