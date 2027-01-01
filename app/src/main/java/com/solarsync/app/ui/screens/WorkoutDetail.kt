package com.solarsync.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.domain.MAX_VALID_BPM
import com.solarsync.app.domain.MIN_VALID_BPM
import com.solarsync.app.domain.Split
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.averageBpm
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.lineChartDescription
import com.solarsync.app.domain.paceText
import com.solarsync.app.domain.trackBpm
import com.solarsync.app.domain.trackDistanceMeters
import com.solarsync.app.domain.trackSplits
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.dimmedBar
import com.solarsync.app.ui.theme.LocalSpotlight
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Composable
fun WorkoutDetailContent(
    summary: WorkoutSummary,
    today: LocalDate,
    modifier: Modifier = Modifier,
    track: List<TrackPoint> = emptyList(),
    onOpenMap: (() -> Unit)? = null,
    onShareGpx: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onRename: ((String) -> Unit)? = null
) {
    val spot = LocalSpotlight.current
    val stats = summary.stats
    val hr = remember(summary.heartRates) { summary.heartRates.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM } }
    val meters = remember(track) { trackDistanceMeters(track) }
    val splits = remember(track) { trackSplits(track) }
    val duration = if (stats.inProgress) "Live" else durationText(stats.durationMin)
    // GPS time, like the splits: waiting before the first fix or after the last one doesn't count.
    val pace = if (meters > 0) paceText((track.last().timestamp - track.first().timestamp) / 1000, meters) else "--"
    val figures = listOfNotNull(
        // Without a route the time is the hero's figure.
        if (meters > 0) "Time" to duration else null,
        if (pace != "--") "Pace" to pace else null,
        stats.avgHr?.let { "Avg bpm" to "$it" },
        stats.maxHr?.let { "Max bpm" to "$it" },
        if (stats.steps > 0) "Steps" to formatCount(stats.steps) else null
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DetailHeader(summary, today, onDelete, onRename)
        if (meters > 0) {
            RoutePanel(track, hr, meters, onOpenMap)
            Row(Modifier.padding(start = 4.dp).semantics(mergeDescendants = true) {}) {
                FitText(
                    String.format(Locale.ENGLISH, "%.2f", meters / 1000),
                    style = SpotType.display,
                    color = spot.text,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline()
                )
                Spacer(Modifier.width(6.dp))
                Text("km", style = SpotType.value, color = spot.muted, modifier = Modifier.alignByBaseline())
            }
        } else {
            HeartPanel(summary, hr, duration)
        }
        FigureTable(figures)
        if (splits.isNotEmpty()) SplitsCard(splits, hr)
        // Without a route the curve is already the hero.
        if (meters > 0) {
            SpotCard("Heart rate", Modifier.fillMaxWidth()) { HeartCurve(summary, hr, 160.dp) }
        }
        if (onShareGpx != null && track.isNotEmpty() && summary.workout.endTime != null) {
            FilledTonalButton(
                onClick = onShareGpx,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = spot.tile, contentColor = spot.text)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Export GPX", style = SpotType.strong.copy(fontSize = 15.sp))
            }
        }
    }
}

private val PanelShape = RoundedCornerShape(32.dp)

@Composable
private fun HeartCurve(summary: WorkoutSummary, hr: List<HeartRateEntity>, height: Dp) {
    val spot = LocalSpotlight.current
    if (hr.size < 2) {
        Text("No heart rate saved", style = SpotType.label, color = spot.muted)
        return
    }
    val end = summary.workout.endTime ?: hr.last().timestamp
    val values = remember(hr) { hr.map { it.bpm.toFloat() } }
    LineAreaChart(
        data = values,
        description = lineChartDescription("Heart rate during workout", values, "bpm"),
        color = spot.heart,
        height = height,
        xLabels = listOf(formatTime(hr.first().timestamp, clockFormat()), formatTime(end, clockFormat()))
    )
}

/** The hero of a workout without a route: how long it took over how the heart did. */
@Composable
private fun HeartPanel(summary: WorkoutSummary, hr: List<HeartRateEntity>, duration: String) {
    val spot = LocalSpotlight.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(PanelShape)
            .background(if (hr.size >= 2) spot.heartCard else spot.card)
            .padding(start = 22.dp, end = 18.dp, top = 20.dp, bottom = 18.dp)
    ) {
        FitText(
            duration,
            style = SpotType.display.copy(fontSize = 80.sp, lineHeight = 88.sp),
            color = spot.text,
            modifier = Modifier.semantics { contentDescription = "Time $duration" }
        )
        Spacer(Modifier.height(14.dp))
        HeartCurve(summary, hr, 190.dp)
    }
}

/** Plain figures on the ground, ruled into rows. */
@Composable
private fun FigureTable(figures: List<Pair<String, String>>) {
    val spot = LocalSpotlight.current
    val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 3
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        figures.chunked(columns).forEach { row ->
            HorizontalDivider(color = spot.tile)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                row.forEach { (label, value) ->
                    Column(Modifier.weight(1f).padding(end = 8.dp).semantics(mergeDescendants = true) {}) {
                        Text(label, style = SpotType.foot, color = spot.muted)
                        FitText(value, style = SpotType.value.copy(fontSize = 22.sp, lineHeight = 28.sp), color = spot.text)
                    }
                }
                if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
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

/** The GPS track on a map, north up: violet at the lowest heart rate, red at the highest. Green starts, the ring ends. */
@Composable
private fun RoutePanel(track: List<TrackPoint>, hr: List<HeartRateEntity>, meters: Double, onOpen: (() -> Unit)?) {
    val spot = LocalSpotlight.current
    val bpm = remember(track, hr) { trackBpm(track, hr) }
    val low = bpm.filterNotNull().minOrNull()
    val high = bpm.filterNotNull().maxOrNull()
    val km = String.format(Locale.ENGLISH, "%.2f km", meters / 1000)
    val byHeart = if (low != null && high != null && low < high) ", coloured by heart rate from $low to $high bpm" else ""
    Box(Modifier.fillMaxWidth().clip(PanelShape)) {
        RouteMap(
            listOf(MapRoute(track, bpm)),
            Modifier.fillMaxWidth().height(312.dp).semantics { contentDescription = "Route of $km$byHeart" },
            foot = if (byHeart.isEmpty()) 0.dp else 24.dp
        )
        // On top of the map, which would otherwise take the touches.
        if (onOpen != null) Box(Modifier.matchParentSize().clickable(onClickLabel = "Open the map", onClick = onOpen))
        if (byHeart.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(CircleShape)
                    .background(spot.card)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$low", style = SpotType.foot, color = spot.muted)
                Box(
                    Modifier
                        .padding(horizontal = 8.dp)
                        .size(width = 96.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(spot.light, spot.heart)))
                )
                Text("$high bpm", style = SpotType.foot, color = spot.muted)
            }
        }
    }
}

/** Pace and heart rate per kilometre in fixed columns; the longest bar is the fastest one. */
@Composable
private fun SplitsCard(splits: List<Split>, hr: List<HeartRateEntity>) {
    val spot = LocalSpotlight.current
    val speeds = remember(splits) { splits.map { (it.meters / it.seconds.coerceAtLeast(1)).toFloat() } }
    val fastest = speeds.max()
    val slow = dimmedBar(spot.muted, spot.card, spot.text)
    val large = LocalDensity.current.fontScale > 1.3f
    // Column widths that grow with the text. Not sp.toDp(): Android scales large sp sizes less than small ones.
    val scale = LocalDensity.current.fontScale
    val nameWidth = 36.dp * scale
    val paceWidth = 44.dp * scale
    val bpmWidth = 30.dp * scale
    SpotCard(
        "Splits",
        Modifier.fillMaxWidth(),
        trailing = {
            // The units, once, over their columns.
            Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("/km", style = SpotType.foot, color = spot.muted, textAlign = TextAlign.End, modifier = Modifier.width(paceWidth))
                Text("bpm", style = SpotType.foot, color = spot.muted, textAlign = TextAlign.End, modifier = Modifier.width(bpmWidth))
            }
        }
    ) {
        splits.forEachIndexed { i, split ->
            val pace = paceText(split.seconds, split.meters)
            val bpm = remember(split, hr) { averageBpm(hr, split.startMs, split.endMs) }
            val name = if (split.meters < 1000) String.format(Locale.ENGLISH, "%.2f", split.meters / 1000) else "${split.km}"
            val bar: @Composable (Modifier) -> Unit = { at ->
                Box(at) {
                    Box(
                        Modifier
                            .fillMaxWidth(speeds[i] / fastest)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(if (speeds[i] == fastest) spot.accentInk else slow)
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(vertical = 6.dp).clearAndSetSemantics {
                    contentDescription = (if (split.meters < 1000) "Last $name km" else "Kilometre $name") + ", $pace" + (bpm?.let { ", $it bpm" } ?: "")
                }
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = SpotType.label, color = spot.muted, maxLines = 1, modifier = Modifier.width(nameWidth))
                    if (large) Spacer(Modifier.weight(1f)) else bar(Modifier.weight(1f))
                    Text(pace.removeSuffix(" /km"), style = SpotType.strong.copy(fontSize = 16.sp), color = spot.text, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(paceWidth))
                    Text(bpm?.let { "$it" } ?: "--", style = SpotType.label, color = spot.muted, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(bpmWidth))
                }
                if (large) bar(Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

private const val MAX_NAME_LENGTH = 40
