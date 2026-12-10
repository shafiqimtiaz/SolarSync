package com.solarsync.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.SolarAmber
import com.solarsync.app.ui.theme.SolarOrange
import com.solarsync.app.viewmodel.AlarmsUiState
import com.solarsync.app.viewmodel.AlarmsViewModel
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun AlarmsScreen(onBack: () -> Unit, viewModel: AlarmsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AlarmsContent(state = state, onChange = viewModel::setAlarm, onBack = onBack)
}

@Composable
fun AlarmsContent(
    state: AlarmsUiState,
    onChange: (AlarmSlot) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Alarms", subtitle = "LS05 WATCH", accent = SolarAmber, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "status", contentType = "card") {
                SolarCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (state.watchReady) "Connected. Changes are sent to the watch now."
                        else "Changes are saved and sent when an LS05 connects.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The watch cannot be read back. This phone keeps the alarms. " +
                            "Only \"Every day\" is confirmed. Check the watch after choosing single days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            itemsIndexed(state.alarms, key = { _, alarm -> alarm.slot }, contentType = { _, _ -> "card" }) { index, alarm ->
                AlarmCard(index + 1, alarm, onChange)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmCard(number: Int, alarm: AlarmSlot, onChange: (AlarmSlot) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val timeText = LocalTime.of(alarm.hour, alarm.minute).format(clockFormat())
    val noDays = alarm.repeatMask == 0

    if (picking) {
        TimePickerDialog(
            title = "Alarm $number",
            hour = alarm.hour,
            minute = alarm.minute,
            is24h = LocalIs24Hour.current,
            onConfirm = { hour, minute ->
                picking = false
                onChange(alarm.copy(hour = hour, minute = minute))
            },
            onDismiss = { picking = false }
        )
    }

    SettingsCard("Alarm $number") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                timeText,
                style = MaterialTheme.typography.headlineMedium,
                color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = "Change time") { picking = true }
                    .wrapContentHeight(Alignment.CenterVertically)
            )
            Switch(
                checked = alarm.enabled,
                onCheckedChange = { onChange(alarm.copy(enabled = it)) },
                enabled = !noDays,
                modifier = Modifier.semantics { contentDescription = "Alarm $number on" },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = SolarOrange
                )
            )
        }
        FlowRow(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DayChip(
                "Every day", alarm.repeatMask == Ls05Protocol.ALARM_EVERY_DAY,
                onClick = { onChange(alarm.copy(repeatMask = Ls05Protocol.ALARM_EVERY_DAY)) }
            )
            DayOfWeek.entries.forEach { day ->
                val bit = Ls05Protocol.alarmDayBit(day)
                DayChip(
                    day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), alarm.repeatMask and bit != 0,
                    onClick = {
                        val mask = alarm.repeatMask xor bit
                        onChange(alarm.copy(repeatMask = mask, enabled = alarm.enabled && mask != 0))
                    }
                )
            }
        }
        if (noDays) {
            Text(
                "Choose at least one day to turn this alarm on.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = SolarOrange.copy(alpha = 0.22f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            selectedBorderColor = SolarOrange.copy(alpha = 0.6f)
        )
    )
}
