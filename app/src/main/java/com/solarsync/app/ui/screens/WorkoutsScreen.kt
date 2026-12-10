package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockFormat
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
import com.solarsync.app.domain.formatCount
import com.solarsync.app.ui.components.*
import com.solarsync.app.service.hasPreciseLocation
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.viewmodel.WorkoutLiveViewModel
import com.solarsync.app.viewmodel.WorkoutsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    onShareGpx: ((WorkoutEntity) -> Unit)? = null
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
                onShareGpx = onShareGpx?.let { share -> { share(summary.workout) } }
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Workouts", subtitle = "Phone and watch", onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "live", contentType = "card") {
                if (activeStartMs != null) {
                    LiveWorkoutCard(
                        startMs = activeStartMs,
                        distanceMeters = activeDistanceMeters,
                        heartRate = activeHeartRate,
                        onStop = onStopLive ?: {}
                    )
                } else if (onStartLive != null) {
                    StartWorkoutCard(onStart = onStartLive, permissionDenied = permissionDenied)
                }
            }
            if (workouts != null && workouts.isEmpty()) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.FitnessCenter,
                        color = ActiveColor,
                        title = "No workouts yet",
                        message = "Start one on your watch (Sport menu) or with the button above."
                    )
                }
            }
            items(workouts.orEmpty(), key = { it.workout.id }, contentType = { "workout" }) { summary ->
                WorkoutCard(summary, today, onClick = { selectedId = summary.workout.id })
            }
        }
    }
}

/** Shown while the phone is recording an outdoor workout. */
@Composable
private fun LiveWorkoutCard(startMs: Long, distanceMeters: Double, heartRate: Int?, onStop: () -> Unit) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsedSec = ((now - startMs) / 1000).coerceAtLeast(0)
    SolarCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconChip(Icons.Rounded.FitnessCenter, size = 40.dp, color = ActiveColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Outdoor workout",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Recording with the phone GPS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "REC",
                style = MaterialTheme.typography.labelMedium,
                color = ActiveColor
            )
        }
        Spacer(Modifier.height(14.dp))
        MetricRow(
            listOf(
                "Time" to elapsedText(elapsedSec),
                "Distance" to String.format(Locale.ENGLISH, "%.2f km", distanceMeters / 1000.0),
                "HR" to (heartRate?.let { "$it bpm" } ?: "--")
            )
        )
        Spacer(Modifier.height(14.dp))
        OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
            Text("Stop workout")
        }
    }
}

@Composable
private fun StartWorkoutCard(onStart: () -> Unit, permissionDenied: Boolean) {
    SolarCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconChip(Icons.Rounded.FitnessCenter, size = 40.dp, color = ActiveColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Outdoor workout",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Records GPS on this phone and your watch's heart rate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Start workout") }
        if (permissionDenied) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Without location permission the phone cannot record the route. You can allow it in Android settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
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
    val stats = summary.stats
    SolarCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconChip(Icons.Rounded.FitnessCenter, size = 40.dp, color = ActiveColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(summary.workout.sportName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    workoutWhen(summary.workout.startTime, today, clockFormat()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        MetricRow(
            listOf(
                "Duration" to if (stats.inProgress) "In progress" else durationText(stats.durationMin),
                "Avg HR" to (stats.avgHr?.let { "$it bpm" } ?: "--"),
                "Steps" to formatCount(stats.steps)
            )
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
    onShareGpx: (() -> Unit)? = null
) {
    val stats = summary.stats
    val hr = remember(summary.heartRates) { summary.heartRates.filter { it.bpm in MIN_VALID_BPM..MAX_VALID_BPM } }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(summary.workout.sportName, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                workoutWhen(summary.workout.startTime, today, clockFormat()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                "No heart-rate readings were saved during this workout.",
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
        Text(
            "Heart rate and steps are counted between the start and end the watch reported.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

