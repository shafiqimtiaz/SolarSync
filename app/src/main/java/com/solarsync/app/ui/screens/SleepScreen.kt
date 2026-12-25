package com.solarsync.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.solarsync.app.ui.theme.dimmedBar
import com.solarsync.app.ui.theme.nightPanel
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.domain.SLEEP_GOAL_MIN
import com.solarsync.app.domain.compactDuration
import com.solarsync.app.domain.nightsByDate
import com.solarsync.app.domain.stageBlocks
import androidx.compose.foundation.clickable
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.domain.SLEEP_TAGS
import com.solarsync.app.domain.TagEffect
import com.solarsync.app.domain.tagEffects
import com.solarsync.app.domain.sleepDebt
import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.clockFormat
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.hourLabel
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.sleepStage
import com.solarsync.app.viewmodel.SleepViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val NIGHT_CHART_DAYS = 7

/** Top to bottom on the hypnogram: lightest sleep up, deepest down. */
private val HYPNOGRAM_ROWS = listOf(SleepStage.AWAKE, SleepStage.REM, SleepStage.LIGHT, SleepStage.DEEP)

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

/** "3h 8m", "42m": the compact form for big numbers and cards. */
internal fun shortDuration(minutes: Int): String =
    if (minutes < 60) "${minutes}m" else "${minutes / 60}h ${minutes % 60}m"

@Composable
fun SleepScreen(
    onBack: (() -> Unit)? = null,
    viewModel: SleepViewModel = hiltViewModel()
) {
    val nights by viewModel.nights.collectAsStateWithLifecycle()
    val canSync by viewModel.canSync.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val sleepGoal by viewModel.sleepGoalMin.collectAsStateWithLifecycle()
    SleepContent(
        nights = nights,
        sleepGoalMin = sleepGoal,
        tags = tags,
        allTags = allTags,
        onToggleTag = viewModel::toggleTag,
        canSync = canSync,
        isSyncing = isSyncing,
        onSync = viewModel::sync,
        onBack = onBack
    )
}

@Composable
fun SleepContent(
    nights: List<SleepNight>,
    tags: Map<LocalDate, Set<String>> = emptyMap(),
    /** [tags] plus the ones the data sets by itself; what the comparison card uses. */
    allTags: Map<LocalDate, Set<String>> = tags,
    onToggleTag: (LocalDate, String) -> Unit = { _, _ -> },
    canSync: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    sleepGoalMin: Int = SLEEP_GOAL_MIN
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Sleep",
            onBack = onBack
        )
        SyncRefreshBox(isSyncing = isSyncing, enabled = canSync, onSync = onSync, modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val last = nights.lastOrNull()
            // The LS05 has not been seen to report REM: leave its row out until a night has some.
            item(key = "night", contentType = "hero") {
                NightPanel(last, nights.any { it.remMin > 0 }, today, sleepGoalMin)
            }
            if (last != null) {
                item(key = "week", contentType = "card") { WeekCard(nights, today, sleepGoalMin) }
                item(key = "timing", contentType = "card") { SleepTimingCard(nights, today, sleepGoalMin) }
                item(key = "tags", contentType = "card") {
                    TagsCard(nights, tags[nights.last().date].orEmpty(), allTags, onToggleTag)
                }
            }
        }
        }
    }
}

/** The night on indigo in both themes: time asleep, the hypnogram and each stage's total. */
@Composable
private fun NightPanel(night: SleepNight?, showRem: Boolean, today: LocalDate, goalMin: Int) {
    CompositionLocalProvider(LocalSpotlight provides LocalSpotlight.current.nightPanel) {
        val spot = LocalSpotlight.current
        val moon = spot.sleepStage(SleepStage.AWAKE)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(spot.card)
                .nightSky(moon, if (night == null) 2.2f else 1f)
                .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = if (night == null) 28.dp else 6.dp)
        ) {
            val label = if (night == null || night.date == today) "Last night"
            else "Woke " + night.date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
            Text(label, style = SpotType.strong, color = spot.muted, modifier = Modifier.semantics { heading() })
            if (night == null) {
                Spacer(Modifier.height(128.dp))
                Text("No sleep yet", style = SpotType.headline, color = spot.text)
                Text("Wear the watch tonight, then sync.", style = SpotType.label, color = spot.muted)
            } else {
                Duration(night.asleepMin, goalMin)
                val rows = if (showRem) HYPNOGRAM_ROWS else HYPNOGRAM_ROWS - SleepStage.REM
                Spacer(Modifier.height(6.dp))
                Hypnogram(night, rows)
                Spacer(Modifier.height(22.dp))
                StageTotals(night, rows.reversed())
                Times(night)
            }
        }
    }
}

/** A thin crescent and a few still stars in the panel's top corner. */
private fun Modifier.nightSky(color: Color, scale: Float): Modifier = drawWithCache {
    val unit = 1.dp.toPx() * scale
    val centre = Offset(size.width - 44 * unit, 42 * unit)
    fun disc(c: Offset, r: Float) = Path().apply { addOval(Rect(c, r)) }
    val crescent = Path.combine(
        PathOperation.Difference,
        disc(centre, 15 * unit),
        disc(centre + Offset(7 * unit, -6 * unit), 13 * unit)
    )
    onDrawBehind {
        drawPath(crescent, color)
        // x from the right edge, y, radius
        listOf(
            Triple(82f, 26f, 1.6f), Triple(104f, 56f, 1f), Triple(70f, 66f, 1.2f),
            Triple(136f, 34f, 1.1f), Triple(20f, 76f, 1f)
        ).forEach { (x, y, r) ->
            drawCircle(color.copy(alpha = 0.6f), r * unit, Offset(size.width - x * unit, y * unit))
        }
    }
}

/** "6h 24m" with small units, and how far that is toward the goal. */
@Composable
private fun Duration(minutes: Int, goalMin: Int) {
    val spot = LocalSpotlight.current
    val unit = SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = spot.muted, letterSpacing = 0.sp)
    val text = buildAnnotatedString {
        if (minutes >= 60) {
            append("${minutes / 60}")
            withStyle(unit) { append("h ") }
        }
        append("${minutes % 60}")
        withStyle(unit) { append("m") }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = SpotType.hero,
            color = spot.text,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { contentDescription = "${formatDuration(minutes)} asleep" }
        )
        Text(
            "${minutes * 100 / goalMin}% of ${compactDuration(goalMin)}",
            style = SpotType.strong,
            color = spot.onAccentInk,
            modifier = Modifier.clip(CircleShape).background(spot.accentInk).padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

/**
 * The night as a stepped ribbon: a row per stage, each stretch where it fell in time, joined to the next by a
 * thin riser, with bed and wake times at the ends of the axis.
 */
@Composable
private fun Hypnogram(night: SleepNight, rows: List<SleepStage>) {
    val spot = LocalSpotlight.current
    val is24h = LocalIs24Hour.current
    val clock = clockFormat()
    val measurer = rememberTextMeasurer()
    val tickStyle = SpotType.foot.copy(color = spot.muted)
    val endStyle = SpotType.strong.copy(color = spot.text)
    val colors = rows.associateWith { spot.sleepStage(it) }
    val zone = ZoneId.systemDefault()
    val start = night.startMs
    val total = (night.endMs - start).coerceAtLeast(1L).toFloat()
    val bed = Instant.ofEpochMilli(start).atZone(zone).format(clock)
    val wake = Instant.ofEpochMilli(night.endMs).atZone(zone).format(clock)
    val firstHour = Instant.ofEpochMilli(start).atZone(zone).withMinute(0).withSecond(0).withNano(0).plusHours(1)
    val hourStep = when {
        total <= 4 * 3_600_000f -> 1L
        total <= 9 * 3_600_000f -> 2L
        else -> 3L
    }
    val ticks = generateSequence(firstHour) { it.plusHours(hourStep) }
        .takeWhile { it.toInstant().toEpochMilli() < night.endMs }
        .map { (it.toInstant().toEpochMilli() - start) / total to hourLabel(it.hour, is24h) }
        .toList()
    val blocks = remember(night) { stageBlocks(night).filter { it.stage in rows } }
    val summary = rows.joinToString { "${stageLabel(it)} ${formatDuration(stageMinutes(night, it))}" }
    // The stages draw in from bedtime to wake, once per night.
    var drawn by rememberSaveable(night.startMs) { mutableStateOf(false) }
    val reveal = remember(night.startMs) { Animatable(if (drawn) 1f else 0f) }
    LaunchedEffect(night.startMs) {
        if (!drawn) {
            reveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
            drawn = true
        }
    }
    val rowH = 36.dp
    val axisH = with(LocalDensity.current) { 18.sp.toDp() } + 12.dp
    Canvas(
        Modifier.fillMaxWidth().height(rowH * rows.size + axisH)
            .semantics { contentDescription = "Sleep stages from $bed to $wake: $summary" }
    ) {
        val row = rowH.toPx()
        val bar = 20.dp.toPx()
        val plotH = row * rows.size
        fun x(ms: Long) = size.width * (ms - start) / total
        fun y(stage: SleepStage) = row * rows.indexOf(stage) + row / 2
        rows.forEach { drawLine(spot.tile, Offset(0f, y(it)), Offset(size.width, y(it)), strokeWidth = 1.dp.toPx()) }
        clipRect(right = size.width * reveal.value) {
            // Risers first, so the capsules sit on top of their ends.
            blocks.zipWithNext { a, b ->
                if (b.startMs - a.endMs > 60_000L) return@zipWithNext
                val from = y(a.stage)
                val to = y(b.stage)
                drawLine(
                    Brush.verticalGradient(listOf(colors.getValue(a.stage), colors.getValue(b.stage)), from, to),
                    Offset(x(b.startMs), from),
                    Offset(x(b.startMs), to),
                    strokeWidth = 2.dp.toPx(),
                    alpha = 0.7f
                )
            }
            blocks.forEach { block ->
                val w = (x(block.endMs) - x(block.startMs)).coerceAtLeast(5.dp.toPx())
                drawRoundRect(
                    colors.getValue(block.stage),
                    Offset(x(block.startMs).coerceAtMost(size.width - w), y(block.stage) - bar / 2),
                    Size(w, bar),
                    CornerRadius(7.dp.toPx())
                )
            }
        }
        val axisY = plotH + 8.dp.toPx()
        val first = measurer.measure(bed, endStyle)
        val last = measurer.measure(wake, endStyle)
        drawText(first, topLeft = Offset(0f, axisY))
        drawText(last, topLeft = Offset(size.width - last.size.width, axisY))
        val gap = 10.dp.toPx()
        var free = first.size.width + gap
        ticks.forEach { (f, text) ->
            val layout = measurer.measure(text, tickStyle)
            val left = size.width * f - layout.size.width / 2f
            if (left >= free && left + layout.size.width <= size.width - last.size.width - gap) {
                drawText(layout, topLeft = Offset(left, axisY + first.firstBaseline - layout.firstBaseline))
                free = left + layout.size.width + gap
            }
        }
    }
}

/** One bar split by each stage's share of the night, then each stage's time, deepest first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageTotals(night: SleepNight, stages: List<SleepStage>) {
    val spot = LocalSpotlight.current
    val colors = stages.associateWith { spot.sleepStage(it) }
    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        stages.forEach { stage ->
            val minutes = stageMinutes(night, stage)
            if (minutes > 0) Box(Modifier.weight(minutes.toFloat()).fillMaxHeight().background(colors.getValue(stage)))
        }
    }
    Spacer(Modifier.height(14.dp))
    val inBed = ((night.endMs - night.startMs) / 60_000L).toInt().coerceAtLeast(1)
    FlowRow(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.3f) 2 else stages.size
    ) {
        stages.forEach { stage ->
            val minutes = stageMinutes(night, stage)
            Column(
                Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = "${stageLabel(stage)} ${formatDuration(minutes)}, ${minutes * 100 / inBed}% of the night"
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors.getValue(stage)))
                    Spacer(Modifier.width(6.dp))
                    Text(stageLabel(stage), style = SpotType.foot, color = spot.muted, maxLines = 1)
                }
                FitText(shortDuration(minutes), style = SpotType.strong.copy(fontSize = 18.sp), color = spot.text)
            }
        }
    }
}

/** Behind "Times": time in bed, efficiency and every stretch of the night. */
@Composable
private fun Times(night: SleepNight) {
    val spot = LocalSpotlight.current
    var open by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape)
            .clickable(role = Role.Button) { open = !open },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (open) "Hide times" else "Times", style = SpotType.strong, color = spot.muted)
        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = spot.muted)
    }
    if (!open) return
    val zone = ZoneId.systemDefault()
    val clock = clockFormat()
    val inBed = ((night.endMs - night.startMs) / 60_000L).toInt().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        listOf("In bed" to shortDuration(inBed), "Efficiency" to "${night.asleepMin * 100 / inBed}%").forEach { (label, value) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(label, style = SpotType.foot, color = spot.muted)
                SpotValue(value)
            }
        }
    }
    stageBlocks(night).forEach { block ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(spot.sleepStage(block.stage)))
            Spacer(Modifier.width(10.dp))
            Text(
                Instant.ofEpochMilli(block.startMs).atZone(zone).format(clock) + " – " +
                    Instant.ofEpochMilli(block.endMs).atZone(zone).format(clock),
                style = SpotType.label,
                color = spot.text,
                modifier = Modifier.weight(1f)
            )
            Text(stageLabel(block.stage), style = SpotType.label, color = spot.muted)
            Spacer(Modifier.width(12.dp))
            Text(
                shortDuration(((block.endMs - block.startMs) / 60_000L).toInt()),
                style = SpotType.label.copy(fontWeight = FontWeight.SemiBold),
                color = spot.text,
                modifier = Modifier.widthIn(min = 52.dp),
                textAlign = TextAlign.End
            )
        }
    }
    Spacer(Modifier.height(12.dp))
}

/** The last seven nights against the goal line; nights with nothing recorded stay as stubs. */
@Composable
private fun WeekCard(nights: List<SleepNight>, today: LocalDate, goalMin: Int) {
    val spot = LocalSpotlight.current
    val days = (NIGHT_CHART_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val asleepByDate = nightsByDate(nights).mapValues { it.value.asleepMin }
    val recorded = days.mapNotNull { asleepByDate[it]?.takeIf { m -> m > 0 } }
    val top = maxOf(recorded.maxOrNull() ?: 0, goalMin * 9 / 8).toFloat()
    val bar = spot.sleepStage(SleepStage.LIGHT)
    val dim = dimmedBar(bar, spot.sleepCard, spot.text)
    // On white the dimmed violet is the violet itself, so tonight goes deeper instead.
    val tonight = if (spot.dark) bar else spot.sleepStage(SleepStage.DEEP)
    val debt = remember(nights, today, goalMin) { sleepDebt(nights, today, goalMin) }
    val description = days.joinToString(
        prefix = "Last 7 nights, goal ${compactDuration(goalMin)}, ${recorded.size} recorded, ${debt.nightsOnGoal} on goal: "
    ) { day ->
        val name = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        "$name ${asleepByDate[day]?.let { formatDuration(it) } ?: "no sleep recorded"}"
    }
    CompositionLocalProvider(LocalSpotlight provides spot.copy(card = spot.sleepCard)) {
        SpotCard("Last 7 nights", Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                listOf(
                    "Average" to if (recorded.isEmpty()) "–" else shortDuration(recorded.sum() / recorded.size),
                    "Sleep debt" to when {
                        debt.nights == 0 -> "–"
                        debt.debtMin == 0 -> "None"
                        else -> shortDuration(debt.debtMin)
                    }
                ).forEach { (label, value) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        SpotValue(value)
                        Text(label, style = SpotType.foot, color = spot.muted)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = description }) {
                val slot = size.width / days.size
                val barW = 18.dp.toPx()
                val goalY = size.height * (1f - goalMin / top)
                days.forEachIndexed { i, day ->
                    val x = slot * i + (slot - barW) / 2
                    val minutes = asleepByDate[day] ?: 0
                    val h = if (minutes > 0) (size.height * minutes / top).coerceAtLeast(barW) else 4.dp.toPx()
                    drawRoundRect(
                        when {
                            minutes <= 0 -> spot.muted.copy(alpha = 0.35f)
                            i == days.lastIndex -> tonight
                            else -> dim
                        },
                        Offset(x, size.height - h),
                        Size(barW, h),
                        CornerRadius(7.dp.toPx())
                    )
                }
                drawLine(
                    spot.muted,
                    Offset(0f, goalY),
                    Offset(size.width, goalY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                days.forEachIndexed { i, day ->
                    val latest = i == days.lastIndex
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = SpotType.foot.copy(fontWeight = if (latest) FontWeight.Bold else FontWeight.Medium),
                        color = if (latest) spot.text else spot.muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** Tags for the latest night, then how far tagged nights run longer or shorter than the others. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsCard(
    nights: List<SleepNight>,
    tagged: Set<String>,
    allTags: Map<LocalDate, Set<String>>,
    onToggle: (LocalDate, String) -> Unit
) {
    val spot = LocalSpotlight.current
    val night = nights.last()
    val ready = remember(nights, allTags) { tagEffects(nights, allTags).filter { it.comparable } }
    SpotCard("What affects sleep", Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SLEEP_TAGS.forEach { tag ->
                val on = tag in tagged
                Row(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(if (on) spot.selected else spot.tile)
                        .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle(night.date, tag) })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (on) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = spot.onSelected, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(tag, style = SpotType.strong, color = if (on) spot.onSelected else spot.text, maxLines = 1)
                }
            }
        }
        if (ready.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Needs ${TagEffect.MIN_COMPARE_NIGHTS} nights with and without", style = SpotType.foot, color = spot.muted)
        }
        // At least an hour to each side, so a few minutes do not fill the bar.
        val scale = ready.maxOfOrNull { kotlin.math.abs(it.differenceMin) }?.coerceAtLeast(60) ?: 60
        ready.forEach { e -> TagBar(e, scale) }
    }
}

/** A bar out from zero: left for less sleep on tagged nights, right for more. */
@Composable
private fun TagBar(effect: TagEffect, scale: Int) {
    val spot = LocalSpotlight.current
    val d = effect.differenceMin
    val small = kotlin.math.abs(d) < 10
    val value = when {
        small -> "No change"
        d > 0 -> "+${shortDuration(d)}"
        else -> "−${shortDuration(-d)}"
    }
    val color = if (d > 0) spot.sleepStage(SleepStage.LIGHT) else spot.warn
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp).clearAndSetSemantics {
            contentDescription = "${effect.tag}: $value. ${formatDuration(effect.taggedAvgMin)} on ${effect.taggedNights} tagged nights, " +
                "${formatDuration(effect.otherAvgMin)} on ${effect.otherNights} others"
        }
    ) {
        Row {
            Text(effect.tag, style = SpotType.label, color = spot.text, modifier = Modifier.weight(1f))
            Text(value, style = SpotType.strong, color = spot.text, maxLines = 1)
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(14.dp)) {
            val h = 8.dp.toPx()
            val y = (size.height - h) / 2
            val mid = size.width / 2
            drawRoundRect(spot.tile, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
            if (!small) {
                val w = (mid * kotlin.math.abs(d) / scale).coerceAtLeast(h)
                drawRoundRect(color, Offset(if (d > 0) mid else mid - w, y), Size(w, h), CornerRadius(h / 2))
            }
            drawRect(spot.text, Offset(mid - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}
