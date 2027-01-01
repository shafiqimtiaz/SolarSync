package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockFormat
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Rowing
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.export.GpxExporter
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.WorkoutSummary
import com.solarsync.app.domain.durationText
import com.solarsync.app.domain.OUTDOOR_SPORT_KIND
import com.solarsync.app.domain.WALK_SPORT_KIND
import com.solarsync.app.domain.WalkCandidate
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.paceText
import com.solarsync.app.ui.components.*
import com.solarsync.app.service.hasPreciseLocation
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.viewmodel.WorkoutLiveViewModel
import com.solarsync.app.viewmodel.WorkoutsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.solarsync.app.domain.compactDuration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WorkoutsScreen(
    onBack: (() -> Unit)? = null,
    onOpenMap: (Long?) -> Unit = {},
    viewModel: WorkoutsViewModel = hiltViewModel(),
    liveModel: WorkoutLiveViewModel = hiltViewModel()
) {
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val active by liveModel.workout.collectAsStateWithLifecycle()
    val activeTrack by liveModel.points.collectAsStateWithLifecycle()
    val distance by liveModel.distanceMeters.collectAsStateWithLifecycle()
    val heartRate by liveModel.heartRate.collectAsStateWithLifecycle()
    val kmAlert by liveModel.kmAlert.collectAsStateWithLifecycle()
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
        onOpenMap = onOpenMap,
        activeId = active?.id,
        activeStartMs = active?.startTime,
        activeDistanceMeters = distance,
        activeTrack = activeTrack,
        activeHeartRate = heartRate,
        permissionDenied = permissionDenied,
        kmAlert = kmAlert,
        onKmAlert = liveModel::setKmAlert,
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
        loadTrack = viewModel::trackFor,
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
    onOpenMap: (Long?) -> Unit = {},
    activeId: Long? = null,
    activeStartMs: Long? = null,
    activeDistanceMeters: Double = 0.0,
    activeTrack: List<TrackPoint> = emptyList(),
    activeHeartRate: Int? = null,
    permissionDenied: Boolean = false,
    kmAlert: Boolean = true,
    onKmAlert: (Boolean) -> Unit = {},
    onStartLive: (() -> Unit)? = null,
    onStopLive: (() -> Unit)? = null,
    onShareGpx: ((WorkoutEntity) -> Unit)? = null,
    loadTrack: suspend (Long) -> List<TrackPoint> = { emptyList() },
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
    // The sheet opens once the track is read, so it doesn't change height while it slides in.
    var track by remember { mutableStateOf<Pair<Long, List<TrackPoint>>?>(null) }
    LaunchedEffect(selectedId) { track = selectedId?.let { it to loadTrack(it) } }

    selected?.takeIf { it.workout.id == track?.first }?.let { summary ->
        ModalBottomSheet(
            onDismissRequest = { selectedId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            WorkoutDetailContent(
                summary, today,
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = ScreenGutter).padding(bottom = 32.dp),
                track = track?.second.orEmpty(),
                onOpenMap = { onOpenMap(summary.workout.id) },
                onShareGpx = onShareGpx?.let { share -> { share(summary.workout) } },
                onDelete = onDeleteWorkout?.let { delete -> { selectedId = null; delete(summary.workout) } },
                onRename = onRenameWorkout?.let { rename -> { name: String -> rename(summary.workout.id, name) } }
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenHeader(title = "Workouts", onBack = onBack) {
                IconButton(onClick = { onOpenMap(null) }, modifier = Modifier.clip(CircleShape).background(LocalSpotlight.current.tile)) {
                    Icon(Icons.Rounded.Map, contentDescription = "Map of all routes")
                }
            }
            // While the phone records, its open workout is the hero, not a row in the history.
            val history = workouts.orEmpty().filterNot { activeStartMs != null && it.workout.startTime == activeStartMs }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
                // The connected gap; separate blocks add their own space on top.
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                item(key = "live", contentType = "card") {
                    val shape = groupShape(first = true, last = walks.isEmpty())
                    if (activeStartMs != null) {
                        LiveWorkoutCard(
                            startMs = activeStartMs,
                            distanceMeters = activeDistanceMeters,
                            heartRate = activeHeartRate,
                            kmAlert = kmAlert,
                            onKmAlert = onKmAlert,
                            onStop = onStopLive ?: {},
                            clock = clock,
                            shape = shape
                        )
                    } else if (onStartLive != null) {
                        StartWorkoutCard(onStartLive, permissionDenied, kmAlert, onKmAlert, shape)
                    }
                }
                if (activeStartMs != null && activeTrack.size > 1) {
                    item(key = "live-map", contentType = "map") {
                        Box(Modifier.padding(vertical = 9.dp).fillMaxWidth().height(260.dp).clip(RoundedCornerShape(SpotRadius))) {
                            RouteMap(
                                listOf(MapRoute(activeTrack)),
                                Modifier.fillMaxSize().semantics { contentDescription = "Your route so far" }
                            )
                            Box(Modifier.matchParentSize().clickable(onClickLabel = "Open the map") { onOpenMap(activeId) })
                        }
                    }
                }
                itemsIndexed(walks, key = { _, walk -> "walk-${walk.startMs}" }, contentType = { _, _ -> "walk" }) { i, walk ->
                    Box(listMotion()) {
                        WalkSuggestionCard(
                            walk, today,
                            onSave = { onSaveWalk(walk.startMs) },
                            onDismiss = { onDismissWalk(walk.startMs) },
                            shape = groupShape(first = i == 0 && activeStartMs == null && onStartLive == null, last = i == walks.lastIndex)
                        )
                    }
                }
                if (workouts != null && workouts.isEmpty() && activeStartMs == null) {
                    item(key = "empty", contentType = "empty") { NoWorkouts(listMotion()) }
                }
                if (history.isNotEmpty()) {
                    item(key = "week", contentType = "week") {
                        Box(listMotion().padding(top = 21.dp)) { WeekSummary(history, today) }
                    }
                }
                itemsIndexed(history, key = { _, it -> it.workout.id }, contentType = { _, _ -> "workout" }) { i, summary ->
                    WorkoutCard(
                        summary, today,
                        onClick = { selectedId = summary.workout.id },
                        shape = groupShape(first = i == 0, last = i == history.lastIndex),
                        modifier = if (i == 0) listMotion().padding(top = 25.dp) else listMotion()
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

private val InnerRadius = 6.dp

/** One connected group: round outside, tight where two pieces meet. */
private fun groupShape(first: Boolean, last: Boolean): Shape {
    val top = if (first) SpotRadius else InnerRadius
    val bottom = if (last) SpotRadius else InnerRadius
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
private fun largeText() = LocalDensity.current.fontScale > 1.3f

/** The hero while nothing records: one big Start button, and the per-kilometre buzz under it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StartWorkoutCard(
    onStart: () -> Unit,
    permissionDenied: Boolean,
    kmAlert: Boolean,
    onKmAlert: (Boolean) -> Unit,
    shape: Shape
) {
    val spot = LocalSpotlight.current
    Column(Modifier.fillMaxWidth().clip(shape).background(spot.accent)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 18.dp, top = 22.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Outdoor workout",
                style = SpotType.headline.copy(fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1.2).sp),
                color = spot.onAccent,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(96.dp)
                    .squish(press)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(spot.onAccent)
                    .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Start an outdoor workout", onClick = onStart),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Start", tint = spot.accent, modifier = Modifier.size(48.dp))
            }
        }
        if (permissionDenied) {
            Text(
                "Allow location to record the route.",
                style = SpotType.strong,
                color = spot.onAccent,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 14.dp)
            )
        }
        KmAlertRow(kmAlert, onKmAlert)
    }
}

/** "Buzz every km" on the accent fill, under a hairline. */
@Composable
private fun KmAlertRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    val spot = LocalSpotlight.current
    HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = spot.onAccent.copy(alpha = 0.16f))
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(start = 22.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Buzz every km", style = SpotType.strong, color = spot.onAccent, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = spot.accent,
                checkedTrackColor = spot.onAccent,
                checkedBorderColor = spot.onAccent,
                uncheckedThumbColor = spot.onAccent,
                uncheckedTrackColor = spot.accent,
                uncheckedBorderColor = spot.onAccent
            )
        )
    }
}

/** Shown while the phone records an outdoor workout: the running clock at hero size, live figures and a solid Stop. */
@Composable
private fun LiveWorkoutCard(
    startMs: Long,
    distanceMeters: Double,
    heartRate: Int?,
    kmAlert: Boolean,
    onKmAlert: (Boolean) -> Unit,
    onStop: () -> Unit,
    clock: () -> Long,
    shape: Shape
) {
    val spot = LocalSpotlight.current
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(startMs) {
        while (true) {
            now = clock()
            delay(1000)
        }
    }
    val elapsedSec = ((now - startMs) / 1000).coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().clip(shape).background(spot.accent)) {
        Column(Modifier.padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Outdoor workout", style = SpotType.strong.copy(fontSize = 16.sp), color = spot.onAccent, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(CircleShape).background(spot.onAccent).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(spot.accent))
                    Spacer(Modifier.width(6.dp))
                    Text("Live", style = SpotType.strong.copy(fontSize = 12.sp), color = spot.accent)
                }
            }
            FitText(
                elapsedText(elapsedSec),
                style = SpotType.display.copy(fontSize = 112.sp, lineHeight = 120.sp),
                color = spot.onAccent,
                modifier = Modifier.padding(top = 8.dp).semantics { contentDescription = "Elapsed ${elapsedText(elapsedSec)}" }
            )
            HeroFigures(
                listOf(
                    "Distance" to String.format(Locale.ENGLISH, "%.2f km", distanceMeters / 1000.0),
                    "Heart" to (heartRate?.let { "$it bpm" } ?: "--"),
                    "Pace" to paceText(elapsedSec, distanceMeters)
                )
            )
            Spacer(Modifier.height(20.dp))
            val press = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .squish(press)
                    .heightIn(min = 64.dp)
                    .clip(CircleShape)
                    .background(spot.onAccent)
                    .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Stop and save the workout", onClick = onStop),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(spot.accent))
                Spacer(Modifier.width(10.dp))
                Text("Stop", style = SpotType.strong.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = spot.accent)
            }
        }
        KmAlertRow(kmAlert, onKmAlert)
    }
}

/** A step-heavy hour offered as a walk: save it to history, or say it wasn't one. */
@Composable
private fun WalkSuggestionCard(walk: WalkCandidate, today: LocalDate, onSave: () -> Unit, onDismiss: () -> Unit, shape: Shape) {
    val spot = LocalSpotlight.current
    val start = Instant.ofEpochMilli(walk.startMs).atZone(ZoneId.systemDefault())
    val day = when (start.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> start.format(DateTimeFormatter.ofPattern("EEE"))
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(spot.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorkoutTile(WALK_SPORT_KIND)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Was this a walk?", style = SpotType.strong.copy(fontSize = 16.sp), color = spot.text)
                Text(
                    "$day ${start.toLocalTime().format(clockFormat())} · ${formatCount(walk.steps)} steps",
                    style = SpotType.foot, color = spot.muted
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WalkButton("No", "Dismiss this walk", spot.tile, spot.text, onDismiss, Modifier.weight(1f))
            WalkButton("Save", "Save as a walk", spot.selected, spot.onSelected, onSave, Modifier.weight(1.6f))
        }
    }
}

@Composable
private fun WalkButton(text: String, label: String, fill: Color, ink: Color, onClick: () -> Unit, modifier: Modifier) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier
            .squish(press)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = SpotType.strong.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), color = ink)
    }
}

/** Under the hero when there is no history yet. */
@Composable
private fun NoWorkouts(modifier: Modifier = Modifier) {
    val spot = LocalSpotlight.current
    Column(modifier.fillMaxWidth().padding(top = 88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0x01, WALK_SPORT_KIND, 0x02).forEach { WorkoutTile(it) }
        }
        Spacer(Modifier.height(18.dp))
        Text("No workouts yet", style = SpotType.headline, color = spot.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(6.dp))
        Text("Or start on the watch", style = SpotType.label, color = spot.muted, textAlign = TextAlign.Center)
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

/** The last seven days, straight on the ground: three figures, then minutes per day as capsules. */
@Composable
private fun WeekSummary(history: List<WorkoutSummary>, today: LocalDate) {
    val spot = LocalSpotlight.current
    val zone = ZoneId.systemDefault()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val week = history.filter { Instant.ofEpochMilli(it.workout.startTime).atZone(zone).toLocalDate() in days }
    val minutesByDay = days.map { d ->
        week.filter { Instant.ofEpochMilli(it.workout.startTime).atZone(zone).toLocalDate() == d }.sumOf { it.stats.durationMin }
    }
    val most = minutesByDay.max().coerceAtLeast(1)
    val description = days.zip(minutesByDay).joinToString(prefix = "Workout minutes, last 7 days: ") { (d, m) ->
        "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())} $m"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text("Last 7 days", style = SpotType.strong, color = spot.muted, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            listOf(
                "Workouts" to "${week.size}",
                "Time" to compactDuration(week.sumOf { it.stats.durationMin }),
                "Steps" to formatCount(week.sumOf { it.stats.steps })
            ).forEach { (label, value) ->
                Column(Modifier.weight(1f).padding(end = 8.dp).semantics(mergeDescendants = true) {}) {
                    FitText(value, style = SpotType.value.copy(fontSize = 32.sp, lineHeight = 38.sp), color = spot.text)
                    Text(label, style = SpotType.foot, color = spot.muted, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp).clearAndSetSemantics { contentDescription = description }) {
            days.forEachIndexed { i, d ->
                val minutes = minutesByDay[i]
                val isToday = i == days.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.width(32.dp).height(104.dp).clip(CircleShape).background(spot.card),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (minutes > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    // Never shorter than a circle, so a short workout still reads as one.
                                    .height(32.dp + 72.dp * (minutes.toFloat() / most))
                                    .clip(CircleShape)
                                    .background(spot.selected)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .size(with(LocalDensity.current) { 26.sp.toDp() })
                            .then(if (isToday) Modifier.background(spot.selected, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                            style = SpotType.foot.copy(fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium),
                            color = if (isToday) spot.onSelected else spot.muted
                        )
                    }
                }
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
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(SpotRadius)
) {
    val spot = LocalSpotlight.current
    val large = largeText()
    val duration = if (summary.stats.inProgress) "Live" else durationText(summary.stats.durationMin)
    val durationStyle = SpotType.value.copy(fontSize = 20.sp, lineHeight = 26.sp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(spot.card)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open workout", onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WorkoutTile(summary.workout.sportKind)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(summary.workout.sportName, style = SpotType.strong.copy(fontSize = 16.sp), color = spot.text, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
            Text(workoutWhen(summary.workout.startTime, today, clockFormat()), style = SpotType.foot, color = spot.muted)
            // Large text has no room for a second column.
            if (large) Text(duration, style = durationStyle, color = spot.text)
        }
        if (!large) {
            Spacer(Modifier.width(10.dp))
            Text(duration, style = durationStyle, color = spot.text, maxLines = 1)
        }
    }
}
