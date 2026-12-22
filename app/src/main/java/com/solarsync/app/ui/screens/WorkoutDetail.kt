package com.solarsync.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.domain.MAX_VALID_BPM
import com.solarsync.app.domain.MIN_VALID_BPM
import com.solarsync.app.domain.Split
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.averageBpm
import com.solarsync.app.domain.compactDuration
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.lineChartDescription
import com.solarsync.app.domain.paceText
import com.solarsync.app.domain.routeShape
import com.solarsync.app.domain.trackBpm
import com.solarsync.app.domain.trackDistanceMeters
import com.solarsync.app.domain.trackSplits
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.LocalSpotlight
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun WorkoutDetailContent(
    summary: WorkoutSummary,
    today: LocalDate,
    modifier: Modifier = Modifier,
    track: List<TrackPoint> = emptyList(),
    onShareGpx: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onRename: ((String) -> Unit)? = null
) {
    val stats = summary.stats
    val hr = remember(summary.heartRates) { summary.heartRates.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM } }
    val meters = remember(track) { trackDistanceMeters(track) }
    val splits = remember(track) { trackSplits(track) }
    val duration = if (stats.inProgress) "Live" else compactDuration(stats.durationMin)
    val avgHr = stats.avgHr?.let { "$it bpm" } ?: "--"
    val maxHr = stats.maxHr?.let { "$it bpm" } ?: "--"
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DetailHeader(summary, today, onDelete, onRename)
        if (meters > 0) {
            SpotHero(label = "Distance", value = String.format(Locale.ENGLISH, "%.2f", meters / 1000), unit = "km") {
                HeroFigures(
                    listOf(
                        "Time" to duration,
                        // GPS time, like the splits: waiting before the first fix or after the last one doesn't count.
                        "Avg pace" to paceText((track.last().timestamp - track.first().timestamp) / 1000, meters),
                        "Avg HR" to avgHr
                    )
                )
            }
            SpotStats(listOf("Max HR" to maxHr, "Steps" to formatCount(stats.steps)))
            RouteCard(track, hr, meters)
        } else {
            SpotHero(label = "Time", value = duration) {
                HeroFigures(listOf("Avg HR" to avgHr, "Max HR" to maxHr, "Steps" to formatCount(stats.steps)))
            }
        }
        if (splits.isNotEmpty()) SplitsCard(splits, hr)
        SpotCard("Heart rate", Modifier.fillMaxWidth()) {
            if (hr.size >= 2) {
                val end = summary.workout.endTime ?: hr.last().timestamp
                val values = remember(hr) { hr.map { it.bpm.toFloat() } }
                LineAreaChart(
                    data = values,
                    description = lineChartDescription("Heart rate during workout", values, "bpm"),
                    color = HeartColor,
                    height = 160.dp,
                    xLabels = listOf(
                        formatTime(hr.first().timestamp, clockFormat()),
                        formatTime(end, clockFormat())
                    )
                )
            } else {
                Text("No heart rate saved", style = SpotType.label, color = LocalSpotlight.current.muted)
            }
        }
        if (onShareGpx != null && track.isNotEmpty() && summary.workout.endTime != null) {
            OutlinedButton(onClick = onShareGpx, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Export GPX")
            }
        }
    }
}

/** The sport's icon, name and start time, with rename and delete behind the menu. */
@Composable
private fun DetailHeader(summary: WorkoutSummary, today: LocalDate, onDelete: (() -> Unit)?, onRename: ((String) -> Unit)?) {
    val spot = LocalSpotlight.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    if (renaming && onRename != null) {
        var name by rememberSaveable { mutableStateOf(summary.workout.sportName) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename workout") },
            text = { OutlinedTextField(name, { name = it.take(MAX_NAME_LENGTH) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { renaming = false; onRename(name) }, enabled = name.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } }
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
        WorkoutTile(summary.workout.sportKind)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                summary.workout.sportName,
                style = MaterialTheme.typography.headlineMedium,
                color = spot.text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(workoutWhen(summary.workout.startTime, today, clockFormat()), style = SpotType.label, color = spot.muted)
        }
        if (onRename != null || onDelete != null) {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Workout options", tint = spot.text)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onRename != null) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; renaming = true }
                        )
                    }
                    if (onDelete != null) {
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

/** Steps between the coolest and the hottest route colour. */
private const val ROUTE_SHADES = 8

/** The GPS track as a line, north up: violet at the lowest heart rate, red at the highest. */
@Composable
private fun RouteCard(track: List<TrackPoint>, hr: List<HeartRateEntity>, meters: Double) {
    val spot = LocalSpotlight.current
    val shape = remember(track) { routeShape(track) }
    val bpm = remember(track, hr) { trackBpm(track, hr) }
    val low = bpm.filterNotNull().minOrNull()
    val high = bpm.filterNotNull().maxOrNull()
    val km = String.format(Locale.ENGLISH, "%.2f km", meters / 1000)
    val byHeart = if (low != null && high != null && low < high) ", coloured by heart rate from $low to $high bpm" else ""
    SpotCard("Route", Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .semantics { contentDescription = "Route of $km$byHeart" }
                .drawWithCache {
                    val inset = 10.dp.toPx()
                    val left = shape.minOf { it.first }
                    val top = shape.minOf { it.second }
                    val wide = shape.maxOf { it.first } - left
                    val tall = shape.maxOf { it.second } - top
                    val scale = min((size.width - 2 * inset) / max(wide, 1f), (size.height - 2 * inset) / max(tall, 1f))
                    val at = shape.map { (x, y) ->
                        Offset(size.width / 2 + (x - left - wide / 2) * scale, size.height / 2 + (y - top - tall / 2) * scale)
                    }
                    // One path per stretch of the same shade, so a long track is still a few draws.
                    val shades = bpm.map { b ->
                        if (b == null || low == null || high == null || low == high) null
                        else ((b - low) * (ROUTE_SHADES - 1f) / (high - low)).roundToInt()
                    }
                    val runs = ArrayList<Pair<Color, Path>>()
                    for (i in 1..at.lastIndex) {
                        if (i == 1 || shades[i] != shades[i - 1]) {
                            val color = shades[i]?.let { lerp(spot.light, spot.heart, it / (ROUTE_SHADES - 1f)) } ?: spot.accentInk
                            runs += color to Path().apply { moveTo(at[i - 1].x, at[i - 1].y) }
                        }
                        runs.last().second.lineTo(at[i].x, at[i].y)
                    }
                    val line = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val dot = 6.dp.toPx()
                    val ring = Stroke(3.dp.toPx())
                    onDrawBehind {
                        runs.forEach { (color, path) -> drawPath(path, color, style = line) }
                        drawCircle(spot.text, dot, at.last())
                        drawCircle(spot.card, dot, at.first())
                        drawCircle(spot.text, dot, at.first(), style = ring)
                    }
                }
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            Text("○ Start   ● Finish", style = SpotType.foot, color = spot.muted, modifier = Modifier.weight(1f))
            if (byHeart.isNotEmpty()) {
                Text("$low", style = SpotType.foot, color = spot.muted)
                Box(
                    Modifier
                        .padding(horizontal = 6.dp)
                        .size(width = 56.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(spot.light, spot.heart)))
                )
                Text("$high bpm", style = SpotType.foot, color = spot.muted)
            }
        }
    }
}

/** Pace and heart rate per kilometre; the longest bar is the fastest one. */
@Composable
private fun SplitsCard(splits: List<Split>, hr: List<HeartRateEntity>) {
    val spot = LocalSpotlight.current
    val speeds = remember(splits) { splits.map { (it.meters / it.seconds.coerceAtLeast(1)).toFloat() } }
    val fastest = speeds.max()
    SpotCard("Splits per km", Modifier.fillMaxWidth()) {
        splits.forEachIndexed { i, split ->
            val pace = paceText(split.seconds, split.meters)
            val bpm = remember(split, hr) { averageBpm(hr, split.startMs, split.endMs) }
            val name = if (split.meters < 1000) String.format(Locale.ENGLISH, "%.2f", split.meters / 1000) else "${split.km}"
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp).clearAndSetSemantics {
                    contentDescription = (if (split.meters < 1000) "Last $name km" else "Kilometre $name") + ", $pace" + (bpm?.let { ", $it bpm" } ?: "")
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(name, style = SpotType.label, color = spot.muted, maxLines = 1, modifier = Modifier.widthIn(min = 34.dp))
                Box(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth(speeds[i] / fastest)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(if (speeds[i] == fastest) spot.accentInk else spot.muted)
                    )
                }
                Text(pace, style = SpotType.strong, color = spot.text, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 72.dp))
                Text(bpm?.let { "$it bpm" } ?: "--", style = SpotType.label, color = spot.muted, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 60.dp))
            }
        }
    }
}

private const val MAX_NAME_LENGTH = 40
