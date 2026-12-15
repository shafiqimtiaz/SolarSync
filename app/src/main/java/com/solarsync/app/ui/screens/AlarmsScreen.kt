package com.solarsync.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.viewmodel.AlarmsUiState
import com.solarsync.app.viewmodel.AlarmsViewModel
import java.time.LocalTime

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
        ScreenHeader(title = "Alarms", subtitle = "LS05 watch", onBack = onBack)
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
                            "Alarms repeat every day: that is the only repeat the watch is known to follow.",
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

@Composable
private fun AlarmCard(number: Int, alarm: AlarmSlot, onChange: (AlarmSlot) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val timeText = LocalTime.of(alarm.hour, alarm.minute).format(clockFormat())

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
                modifier = Modifier.semantics { contentDescription = "Alarm $number on" },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary
                )
            )
        }
        Text(
            "Every day",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
    }
}
