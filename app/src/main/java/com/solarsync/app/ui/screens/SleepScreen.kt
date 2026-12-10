package com.solarsync.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.Intent
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.clockSecondsFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.viewmodel.SleepViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private const val NIGHT_CHART_DAYS = 7

@Composable
private fun stageColor(stage: SleepStage): Color = when (stage) {
    SleepStage.DEEP -> lerp(SleepColor, Color.Black, 0.45f)
    SleepStage.LIGHT -> SleepColor
    SleepStage.REM -> lerp(SleepColor, Color.White, 0.45f)
    SleepStage.AWAKE -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
}

private fun stageLabel(stage: SleepStage): String = when (stage) {
    SleepStage.DEEP -> "Deep"
    SleepStage.LIGHT -> "Light"
    SleepStage.REM -> "REM"
    SleepStage.AWAKE -> "Awake"
}

private fun stageMinutes(night: SleepNight, stage: SleepStage): Int = when (stage) {
    SleepStage.DEEP -> night.deepMin
    SleepStage.LIGHT -> night.lightMin
    SleepStage.REM -> night.remMin
    SleepStage.AWAKE -> night.awakeMin
}

internal fun formatDuration(minutes: Int): String =
    if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"

@Composable
fun SleepScreen(
    onBack: (() -> Unit)? = null,
    viewModel: SleepViewModel = hiltViewModel()
) {
    val frames by viewModel.frames.collectAsStateWithLifecycle()
    val frameCount by viewModel.frameCount.collectAsStateWithLifecycle()
    val nights by viewModel.nights.collectAsStateWithLifecycle()
    val canFetch by viewModel.canFetch.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SleepContent(
        nights = nights,
        frames = frames,
        frameCount = frameCount,
        canFetch = canFetch,
        onFetch = viewModel::fetchFromWatch,
        onShare = { shareFrames(context, frames) },
        onBack = onBack
    )
}

@Composable
fun SleepContent(
    nights: List<SleepNight>,
    frames: List<SleepFrameEntity>,
    frameCount: Int,
    canFetch: Boolean,
    onFetch: () -> Unit,
    onShare: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now()
) {
    var rawExpanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Sleep",
            subtitle = "Haylou Solar LS05",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val last = nights.lastOrNull()
            if (last == null) {
                item(key = "note", contentType = "card") {
                    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                        Text(
                            "No sleep decoded yet. Wear the watch overnight, then sync or tap Fetch from watch. " +
                                "SolarSync's sleep decoding is based on a related watch and has not been confirmed on the LS05 yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Captured frames: $frameCount",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                item(key = "last", contentType = "card") { LastNightCard(last) }
            }
            item(key = "week", contentType = "card") { WeekCard(nights, today) }
            item(key = "fetch", contentType = "action") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onFetch, enabled = canFetch, modifier = Modifier.fillMaxWidth()) {
                        Text("Fetch from watch")
                    }
                    if (frames.isNotEmpty()) {
                        OutlinedButton(onClick = onShare, modifier = Modifier.fillMaxWidth()) {
                            Text("Share raw frames")
                        }
                    }
                }
            }
            item(key = "raw", contentType = "card") {
                SolarCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { rawExpanded = !rawExpanded },
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Raw sleep frames ($frameCount)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (rawExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (rawExpanded) {
                if (frames.isEmpty()) {
                    item(key = "empty", contentType = "card") {
                        EmptyStateCard(
                            icon = Icons.Rounded.Bedtime,
                            color = SleepColor,
                            title = "No sleep frames captured yet",
                            message = "Connect and sync your watch. Sleep frames arrive as 0x1D/0x1E pushes.",
                            actionLabel = null,
                            onAction = {}
                        )
                    }
                } else {
                    items(frames, key = { it.id }) { frame ->
                        SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                            ValueRow(
                                primary = if (frame.kind == "SLEEP_HEADER") "Sleep header (0x1D)" else "Sleep record (0x1E)",
                                secondary = formatTime(frame.timestamp, clockSecondsFormat()),
                                value = ""
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                frame.hex,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LastNightCard(night: SleepNight) {
    val zone = ZoneId.systemDefault()
    val clock = clockFormat()
    val bed = Instant.ofEpochMilli(night.startMs).atZone(zone).format(clock)
    val wake = Instant.ofEpochMilli(night.endMs).atZone(zone).format(clock)
    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
        Text("Last night", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            formatDuration(night.asleepMin),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "$bed - $wake",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        val colors = SleepStage.values().toList().associateWith { stageColor(it) }
        val total = (night.endMs - night.startMs).coerceAtLeast(1L).toFloat()
        Canvas(modifier = Modifier.fillMaxWidth().height(36.dp)) {
            night.spans.forEach { span ->
                val x = size.width * (span.startMs - night.startMs) / total
                val w = size.width * (span.endMs - span.startMs) / total
                drawRect(colors.getValue(span.stage), topLeft = Offset(x, 0f), size = Size(w, size.height))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SleepStage.values().toList().forEach { stage ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(8.dp)) { drawCircle(colors.getValue(stage)) }
                        Spacer(Modifier.width(6.dp))
                        Text(stageLabel(stage), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        formatDuration(stageMinutes(night, stage)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekCard(nights: List<SleepNight>, today: LocalDate) {
    val days = (NIGHT_CHART_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val asleepByDate = nights.associate { it.date to it.asleepMin }
    val maxMin = (asleepByDate.filterKeys { it in days }.values.maxOrNull() ?: 0).coerceAtLeast(8 * 60)
    val barColor = SleepColor
    val slotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
        Text("Last 7 nights", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            val slot = size.width / days.size
            val barW = slot * 0.5f
            days.forEachIndexed { i, day ->
                val x = slot * i + (slot - barW) / 2
                drawRect(slotColor, topLeft = Offset(x, 0f), size = Size(barW, size.height))
                val minutes = asleepByDate[day] ?: 0
                if (minutes > 0) {
                    val h = size.height * (minutes.toFloat() / maxMin).coerceAtMost(1f)
                    drawRect(barColor, topLeft = Offset(x, size.height - h), size = Size(barW, h))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            days.forEach { day ->
                val minutes = asleepByDate[day]
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        if (minutes == null) "-" else String.format(Locale.US, "%.1f h", minutes / 60f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private fun shareFrames(context: Context, frames: List<SleepFrameEntity>) {
    val zone = ZoneId.systemDefault()
    val text = frames.asReversed().joinToString("\n") {
        "${Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDateTime()} ${it.hex}"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "SolarSync sleep frames")
        putExtra(Intent.EXTRA_TEXT, "Time zone: $zone\n$text")
    }
    context.startActivity(Intent.createChooser(intent, "Share sleep frames"))
}
