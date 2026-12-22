package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockFormat
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Rowing
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.export.GpxExporter
import com.solarsync.app.domain.MAX_VALID_BPM
import com.solarsync.app.domain.MIN_VALID_BPM
import com.solarsync.app.domain.lineChartDescription
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.OUTDOOR_SPORT_KIND
import com.solarsync.app.domain.WALK_SPORT_KIND
import com.solarsync.app.domain.WalkCandidate
import com.solarsync.app.domain.formatCount
import com.solarsync.app.ui.components.*
import com.solarsync.app.service.hasPreciseLocation
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.viewmodel.WorkoutLiveViewModel
import com.solarsync.app.viewmodel.WorkoutsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.TextButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WorkoutsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: WorkoutsViewModel = hiltViewModel(),
    liveModel: WorkoutLiveViewModel = hiltViewModel()
) {
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val active by liveModel.workout.collectAsStateWithLifecycle()
    val distance by liveModel.distanceMeters.collectAsStateWithLifecycle()
    val heartRate by liveModel.heartRate.collectAsStateWithLifecycle()
    val walks by viewModel.walks.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            permissionDenied = false
            liveModel.start(context)
        } else {
            permissionDenied = true
        }
    }

    WorkoutsContent(
        workouts = workouts,
        onBack = onBack,
        activeStartMs = active?.startTime,
        activeDistanceMeters = distance,
        activeHeartRate = heartRate,
        permissionDenied = permissionDenied,
        walks = walks,
        onSaveWalk = viewModel::saveWalk,
        onDismissWalk = viewModel::dismissWalk,
        onDeleteWorkout = { workout ->
            scope.launch {
                val undo = viewModel.deleteWorkout(workout)
                val result = snackbar.showSnackbar("Workout deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) undo()
            }
        },
        snackbar = snackbar,
        onRenameWorkout = viewModel::renameWorkout,
        onStartLive = {
            if (hasPreciseLocation(context)) liveModel.start(context)
            else permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        },
        onStopLive = { liveModel.stop(context) },
        onShareGpx = { workout ->
            scope.launch {
                val gpx = liveModel.gpxFor(workout)
                if (gpx == null) {
                    Toast.makeText(context, "This workout has no GPS track.", Toast.LENGTH_SHORT).show()
                } else {
                    val file = runCatching { GpxExporter.write(context, workout, gpx) }.getOrNull()
                    if (file == null) {
                        Toast.makeText(context, "Cannot write the GPX file.", Toast.LENGTH_SHORT).show()
                    } else {
                        GpxExporter.share(context, file)
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsContent(
    workouts: List<WorkoutSummary>?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    activeStartMs: Long? = null,
    activeDistanceMeters: Double = 0.0,
    activeHeartRate: Int? = null,
    permissionDenied: Boolean = false,
    onStartLive: (() -> Unit)? = null,
    onStopLive: (() -> Unit)? = null,
    onShareGpx: ((WorkoutEntity) -> Unit)? = null,
    walks: List<WalkCandidate> = emptyList(),
    onSaveWalk: (Long) -> Unit = {},
    onDismissWalk: (Long) -> Unit = {},
    onDeleteWorkout: ((WorkoutEntity) -> Unit)? = null,
    onRenameWorkout: ((Long, String) -> Unit)? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    clock: () -> Long = System::currentTimeMillis
) {
    // The id survives rotation and process death; the summary itself is looked up again from the list.
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = selectedId?.let { id -> workouts?.firstOrNull { it.workout.id == id } }

    selected?.let { summary ->
        ModalBottomSheet(
            onDismissRequest = { selectedId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            WorkoutDetailContent(
                summary, today,
                modifier = Modifier.padding(horizontal = ScreenGutter).padding(bottom = 32.dp),
                onShareGpx = onShareGpx?.let { share -> { share(summary.workout) } },
                onDelete = onDeleteWorkout?.let { delete -> { selectedId = null; delete(summary.workout) } },
                onRename = onRenameWorkout?.let { rename -> { name: String -> rename(summary.workout.id, name) } }
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenHeader(title = "Workouts", subtitle = "Phone and watch", onBack = onBack)
            // While the phone records, its open workout is the hero, not a row in the history.
            val history = workouts.orEmpty().filterNot { activeStartMs != null && it.workout.startTime == activeStartMs }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "live", contentType = "card") {
                    if (activeStartMs != null) {
                        LiveWorkoutCard(
                            startMs = activeStartMs,
                            distanceMeters = activeDistanceMeters,
                            heartRate = activeHeartRate,
                            onStop = onStopLive ?: {},
                            clock = clock
                        )
                    } else if (onStartLive != null) {
                        StartWorkoutCard(onStart = onStartLive, permissionDenied = permissionDenied, empty = workouts?.isEmpty() == true)
                    }
                }
                items(walks, key = { "walk-${it.startMs}" }, contentType = { "walk" }) { walk ->
                    Box(listMotion()) {
                        WalkSuggestionCard(walk, today, onSave = { onSaveWalk(walk.startMs) }, onDismiss = { onDismissWalk(walk.startMs) })
                    }
                }
                if (workouts != null && workouts.isEmpty() && onStartLive == null) {
                    item(key = "empty", contentType = "card") {
                        EmptyStateCard(
                            modifier = listMotion(),
                            icon = Icons.Rounded.FitnessCenter,
                            color = LocalSpotlight.current.accentInk,
                            title = "No workouts yet",
                            message = "Start one from the watch's Sport menu."
                        )
                    }
                }
                if (history.isNotEmpty()) {
                    item(key = "week", contentType = "week") { Box(listMotion()) { WeekSummaryCard(history, today) } }
                    item(key = "history-title", contentType = "title") {
                        Text(
                            "History",
                            style = SpotType.strong,
                            color = LocalSpotlight.current.muted,
                            modifier = listMotion().padding(start = 4.dp, top = 8.dp).semantics { heading() }
                        )
                    }
                }
                items(history, key = { it.workout.id }, contentType = { "workout" }) { summary ->
                    WorkoutCard(summary, today, onClick = { selectedId = summary.workout.id }, modifier = listMotion())
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** Shown while the phone records an outdoor workout: the running clock at hero size, live figures and a solid Stop. */
@Composable
private fun LiveWorkoutCard(startMs: Long, distanceMeters: Double, heartRate: Int?, onStop: () -> Unit, clock: () -> Long) {
    val spot = LocalSpotlight.current
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(startMs) {
        while (true) {
            now = clock()
            delay(1000)
        }
    }
    val elapsedSec = ((now - startMs) / 1000).coerceAtLeast(0)
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.accent)
            .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Outdoor workout", style = SpotType.strong, color = spot.onAccent, modifier = Modifier.weight(1f), maxLines = 1)
            Row(
                Modifier.clip(CircleShape).background(spot.onAccent).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).graphicsLayer { alpha = pulse }.clip(CircleShape).background(spot.accent))
                Spacer(Modifier.width(6.dp))
                Text("Live", style = SpotType.strong.copy(fontSize = 12.sp), color = spot.accent)
            }
        }
        FitText(
            elapsedText(elapsedSec),
            style = SpotType.hero,
            color = spot.onAccent,
            modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = "Elapsed ${elapsedText(elapsedSec)}" }
        )
        Text("Recording with the phone GPS", style = SpotType.label, color = spot.onAccentSoft)
        HeroFigures(
            listOf(
                "Distance" to String.format(Locale.ENGLISH, "%.2f km", distanceMeters / 1000.0),
                "Heart rate" to (heartRate?.let { "$it bpm" } ?: "--"),
                "Pace" to paceText(elapsedSec, distanceMeters)
            )
        )
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(CircleShape)
                .background(spot.onAccent)
                .clickable(role = Role.Button, onClickLabel = "Stop and save the workout", onClick = onStop),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(spot.accent))
                Spacer(Modifier.width(10.dp))
                Text("Stop workout", style = SpotType.strong.copy(fontSize = 15.sp), color = spot.accent)
            }
        }
    }
}

/** Minutes per kilometre once there is enough distance to mean something. */
internal fun paceText(elapsedSec: Long, distanceMeters: Double): String {
    if (distanceMeters < 50.0 || elapsedSec <= 0) return "--"
    val secPerKm = (elapsedSec / (distanceMeters / 1000.0)).toLong()
    if (secPerKm >= 60 * 60) return "--"
    return String.format(Locale.ENGLISH, "%d:%02d /km", secPerKm / 60, secPerKm % 60)
}

/** As Today's workout card: icon tile, what it does, and a Start pill in the accent. */
/** A step-heavy hour offered as a walk: save it to history, or say it wasn't one. */
@Composable
private fun WalkSuggestionCard(walk: WalkCandidate, today: LocalDate, onSave: () -> Unit, onDismiss: () -> Unit) {
    val spot = LocalSpotlight.current
    val start = Instant.ofEpochMilli(walk.startMs).atZone(ZoneId.systemDefault())
    val day = when (start.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> start.format(DateTimeFormatter.ofPattern("EEE"))
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SpotRadius)).background(spot.card).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Walk?", style = SpotType.strong.copy(fontSize = 15.sp), color = spot.text, maxLines = 1)
            Text(
                "$day ${start.toLocalTime().format(clockFormat())} · ${formatCount(walk.steps)} steps",
                style = SpotType.foot.copy(fontSize = 12.sp), color = spot.muted, maxLines = 1
            )
        }
        TextButton(onClick = onDismiss) { Text("No", color = spot.muted) }
        val press = remember { MutableInteractionSource() }
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .squish(press)
                .heightIn(min = 40.dp)
                .clip(CircleShape)
                .background(spot.selected)
                .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Save as a walk", onClick = onSave)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Save", style = SpotType.strong.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), color = spot.onSelected)
        }
    }
}

@Composable
private fun StartWorkoutCard(onStart: () -> Unit, permissionDenied: Boolean, empty: Boolean) {
    val spot = LocalSpotlight.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SpotRadius)).background(spot.card).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorkoutTile(OUTDOOR_SPORT_KIND)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (empty) "No workouts yet" else "Outdoor workout",
                    style = SpotType.strong.copy(fontSize = 15.sp),
                    color = spot.text,
                    maxLines = 1
                )
                Text(
                    if (empty) "Or start on the watch" else "Phone GPS, watch heart rate",
                    style = SpotType.foot.copy(fontSize = 12.sp),
                    color = spot.muted,
                    maxLines = 2
                )
            }
            Spacer(Modifier.width(10.dp))
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .squish(press)
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .background(spot.selected)
                    .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Start an outdoor workout", onClick = onStart)
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Start", style = SpotType.strong.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), color = spot.onSelected)
            }
        }
        if (permissionDenied) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Needs location permission to record the route.",
                style = SpotType.foot.copy(fontSize = 12.sp),
                color = spot.warn
            )
        }
    }
}

/** By kind, not name, because names can be edited. Watch kinds are the ones in LsProtocol. */
internal fun sportIcon(kind: Int?): ImageVector = when (kind) {
    0x01, 0x09, 0x15 -> Icons.AutoMirrored.Rounded.DirectionsRun
    0x02 -> Icons.AutoMirrored.Rounded.DirectionsBike
    0x08 -> Icons.Rounded.Terrain
    0x0A -> Icons.Rounded.SportsBasketball
    0x0B -> Icons.Rounded.SportsSoccer
    0x12 -> Icons.Rounded.PedalBike
    0x13 -> Icons.Rounded.SelfImprovement
    0x16 -> Icons.Rounded.SportsGymnastics
    0x17 -> Icons.Rounded.Rowing
    OUTDOOR_SPORT_KIND -> Icons.Rounded.Route
    WALK_SPORT_KIND -> Icons.AutoMirrored.Rounded.DirectionsWalk
    else -> Icons.Rounded.FitnessCenter
}

@Composable
internal fun WorkoutTile(kind: Int?) {
    val spot = LocalSpotlight.current
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(spot.tile), contentAlignment = Alignment.Center) {
        Icon(sportIcon(kind), contentDescription = null, tint = spot.accentInk, modifier = Modifier.size(22.dp))
    }
}

/** The last seven days: how many workouts, how long, how many steps, and minutes per day as thin capsules. */
@Composable
private fun WeekSummaryCard(history: List<WorkoutSummary>, today: LocalDate) {
    val spot = LocalSpotlight.current
    val zone = ZoneId.systemDefault()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val week = history.filter { Instant.ofEpochMilli(it.workout.startTime).atZone(zone).toLocalDate() in days }
    val minutesByDay = days.map { d ->
        week.filter { Instant.ofEpochMilli(it.workout.startTime).atZone(zone).toLocalDate() == d }.sumOf { it.stats.durationMin }.toFloat()
    }
    SpotCard("Last 7 days", Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf(
                "Workouts" to "${week.size}",
                "Time" to durationText(week.sumOf { it.stats.durationMin }),
                "Steps" to formatCount(week.sumOf { it.stats.steps })
            ).forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = SpotType.foot, color = spot.muted, maxLines = 1)
                    FitText(value, style = SpotType.value.copy(fontSize = 22.sp, lineHeight = 28.sp), color = spot.text)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        ThinBars(
            values = minutesByDay,
            color = spot.accentInk,
            dim = spot.accentInk,
            highlight = null,
            barWidth = 10.dp,
            description = days.zip(minutesByDay).joinToString(prefix = "Workout minutes, last 7 days: ") { (d, m) ->
                "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())} ${m.toInt()}"
            },
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp)
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, d ->
                Text(
                    d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                    style = SpotType.foot.copy(fontWeight = if (i == days.lastIndex) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (i == days.lastIndex) spot.text else spot.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

internal fun elapsedText(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.ENGLISH, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ENGLISH, "%d:%02d", m, s)
}

internal fun workoutWhen(startMs: Long, today: LocalDate, clock: DateTimeFormatter): String {
    val start = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault())
    val time = start.format(clock)
    val day = start.toLocalDate()
    return when (day) {
        today -> "Today, $time"
        today.minusDays(1) -> "Yesterday, $time"
        else -> "${day.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH))}, $time"
    }
}

@Composable
internal fun WorkoutCard(
    summary: WorkoutSummary,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val spot = LocalSpotlight.current
    val stats = summary.stats
    val details = listOfNotNull(
        workoutWhen(summary.workout.startTime, today, clockFormat()),
        stats.avgHr?.let { "$it bpm avg" },
        stats.steps.takeIf { it > 0 }?.let { "${formatCount(it)} steps" }
    ).joinToString(" · ")
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.card)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open workout", onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WorkoutTile(summary.workout.sportKind)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(summary.workout.sportName, style = SpotType.strong.copy(fontSize = 15.sp), color = spot.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(details, style = SpotType.foot.copy(fontSize = 12.sp), color = spot.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (stats.inProgress) "Live" else durationText(stats.durationMin),
            style = SpotType.strong,
            color = spot.text,
            maxLines = 1,
            modifier = Modifier.clip(CircleShape).background(spot.tile).padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

/** Equal-width columns of a small label over a value. */
@Composable
internal fun MetricRow(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth()) {
        items.forEach { (label, value) ->
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun WorkoutDetailContent(
    summary: WorkoutSummary,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onShareGpx: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onRename: ((String) -> Unit)? = null
) {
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
    val stats = summary.stats
    val hr = remember(summary.heartRates) { summary.heartRates.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM } }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(summary.workout.sportName, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    workoutWhen(summary.workout.startTime, today, clockFormat()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onRename != null || onDelete != null) {
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Workout options", tint = MaterialTheme.colorScheme.onSurface)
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
        MetricRow(
            listOf(
                "Duration" to if (stats.inProgress) "In progress" else durationText(stats.durationMin),
                "Steps" to formatCount(stats.steps)
            )
        )
        MetricRow(
            listOf(
                "Average HR" to (stats.avgHr?.let { "$it bpm" } ?: "--"),
                "Max HR" to (stats.maxHr?.let { "$it bpm" } ?: "--")
            )
        )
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
            Text(
                "No heart rate saved",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onShareGpx != null && summary.workout.endTime != null) {
            OutlinedButton(onClick = onShareGpx, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Export GPX")
            }
        }
    }
}

private const val MAX_NAME_LENGTH = 40
