package com.solarsync.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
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
import com.solarsync.app.domain.stageBlocks
import androidx.compose.foundation.clickable
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.domain.SLEEP_TAGS
import com.solarsync.app.domain.TagEffect
import com.solarsync.app.domain.bodyClock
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
import java.time.LocalTime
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
            subtitle = "Haylou Solar LS05",
            onBack = onBack
        )
        SyncRefreshBox(isSyncing = isSyncing, enabled = canSync, onSync = onSync, modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val last = nights.lastOrNull()
            if (last == null) {
                item(key = "note", contentType = "card") {
                    SpotCard("Last night", Modifier.fillMaxWidth()) {
                        Text(
                            "No sleep yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalSpotlight.current.muted
                        )
                    }
                }
            } else {
                item(key = "hero", contentType = "hero") { NightHero(last, today, sleepGoalMin) }
                item(key = "hypnogram", contentType = "card") { HypnogramCard(last) }
                item(key = "stages", contentType = "stages") { StageGrid(last) }
            }
            item(key = "week", contentType = "card") { WeekCard(nights, today, sleepGoalMin) }
            if (nights.isNotEmpty()) {
                item(key = "windows", contentType = "card") { SleepWindowsCard(nights, today) }
                item(key = "clock", contentType = "card") { BodyClockCard(nights, today, sleepGoalMin) }
                item(key = "tags", contentType = "card") { TagNightCard(nights.last(), tags[nights.last().date].orEmpty(), onToggleTag) }
                item(key = "experiments", contentType = "card") { ExperimentsCard(nights, allTags) }
            }
        }
        }
    }
}

/** Asleep time against the goal, the bed window, and how much of it was sleep. */
@Composable
private fun NightHero(night: SleepNight, today: LocalDate, goalMin: Int) {
    val zone = ZoneId.systemDefault()
    val clock = clockFormat()
    val bed = Instant.ofEpochMilli(night.startMs).atZone(zone).format(clock)
    val wake = Instant.ofEpochMilli(night.endMs).atZone(zone).format(clock)
    val inBed = ((night.endMs - night.startMs) / 60_000L).toInt().coerceAtLeast(1)
    val goalPct = (night.asleepMin * 100 / goalMin)
    val label = if (night.date == today) "Last night" else "Woke " + night.date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
    SpotHero(
        label = label,
        value = shortDuration(night.asleepMin),
        chip = "$goalPct% of goal",
        sub = "$bed – $wake"
    ) {
        HeroMeter(
            progress = night.asleepMin.toFloat() / goalMin,
            description = "${formatDuration(night.asleepMin)} asleep of the ${compactDuration(goalMin)} goal"
        )
        HeroFigures(
            listOf(
                "In bed" to shortDuration(inBed),
                "Efficiency" to "${night.asleepMin * 100 / inBed}%",
                "Goal" to compactDuration(goalMin)
            )
        )
    }
}

/** The night as a hypnogram: one row per stage, each stretch where it fell in time, hour ticks below. */
@Composable
private fun HypnogramCard(night: SleepNight) {
    val spot = LocalSpotlight.current
    val is24h = LocalIs24Hour.current
    val measurer = rememberTextMeasurer()
    val tickStyle = SpotType.foot.copy(color = spot.muted)
    val colors = HYPNOGRAM_ROWS.associateWith { spot.sleepStage(it) }
    val zone = ZoneId.systemDefault()
    val start = night.startMs
    val total = (night.endMs - start).coerceAtLeast(1L).toFloat()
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
    val summary = HYPNOGRAM_ROWS.joinToString { "${stageLabel(it)} ${formatDuration(stageMinutes(night, it))}" }
    // The stages draw in from bedtime to wake, once per night.
    var drawn by rememberSaveable(night.startMs) { mutableStateOf(false) }
    val reveal = remember(night.startMs) { Animatable(if (drawn) 1f else 0f) }
    LaunchedEffect(night.startMs) {
        if (!drawn) {
            reveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
            drawn = true
        }
    }
    var showTimes by rememberSaveable { mutableStateOf(false) }
    SpotCard(
        "Stages",
        Modifier.fillMaxWidth(),
        trailing = {
            Text(
                if (showTimes) "Hide times" else "Times",
                style = SpotType.foot.copy(fontWeight = FontWeight.SemiBold),
                color = spot.accentInk,
                modifier = Modifier.clickable(role = Role.Button) { showTimes = !showTimes }.padding(4.dp)
            )
        }
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Sleep stages: $summary" }) {
            Column(Modifier.padding(end = 10.dp)) {
                HYPNOGRAM_ROWS.forEach { stage ->
                    Box(Modifier.height(28.dp), contentAlignment = Alignment.CenterStart) {
                        Text(stageLabel(stage), style = SpotType.foot, color = spot.muted, maxLines = 1)
                    }
                }
            }
            Canvas(Modifier.weight(1f).height(28.dp * HYPNOGRAM_ROWS.size + 22.dp)) {
                val rowH = 28.dp.toPx()
                val barH = 14.dp.toPx()
                val plotH = rowH * HYPNOGRAM_ROWS.size
                ticks.forEach { (f, _) ->
                    drawLine(spot.tile, Offset(size.width * f, 0f), Offset(size.width * f, plotH), strokeWidth = 1.dp.toPx())
                }
                HYPNOGRAM_ROWS.forEachIndexed { row, _ ->
                    val y = rowH * row + rowH / 2
                    drawLine(spot.tile, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                }
                clipRect(right = size.width * reveal.value) {
                night.spans.forEach { span ->
                    val row = HYPNOGRAM_ROWS.indexOf(span.stage)
                    val x = size.width * (span.startMs - start) / total
                    val w = (size.width * (span.endMs - span.startMs) / total).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        colors.getValue(span.stage),
                        Offset(x, rowH * row + (rowH - barH) / 2),
                        Size(w.coerceAtMost(size.width - x), barH),
                        CornerRadius(barH / 2, barH / 2)
                    )
                }
                }
                ticks.forEach { (f, text) ->
                    val layout = measurer.measure(text, tickStyle)
                    val x = (size.width * f - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                    drawText(layout, topLeft = Offset(x, plotH + 6.dp.toPx()))
                }
            }
        }
        if (showTimes) {
            val clock = clockFormat()
            Spacer(Modifier.height(12.dp))
            stageBlocks(night).forEach { block ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors.getValue(block.stage)))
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
        }
    }
}

/** Each stage as a card, two to a row: time, share of the night in bed, and a thin capsule of that share. */
@Composable
private fun StageGrid(night: SleepNight) {
    val inBed = ((night.endMs - night.startMs) / 60_000L).toInt().coerceAtLeast(1)
    val order = listOf(SleepStage.DEEP, SleepStage.LIGHT, SleepStage.REM, SleepStage.AWAKE)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        order.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { stage -> StageCard(stage, stageMinutes(night, stage), inBed, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StageCard(stage: SleepStage, minutes: Int, inBed: Int, modifier: Modifier) {
    val spot = LocalSpotlight.current
    val share = (minutes.toFloat() / inBed).coerceIn(0f, 1f)
    val pct = (share * 100).toInt()
    SpotCard(
        stageLabel(stage),
        modifier.semantics(mergeDescendants = true) {},
        trailing = { Text("$pct%", style = SpotType.strong, color = spot.text) }
    ) {
        SpotValue(shortDuration(minutes))
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(spot.tile)) {
            if (minutes > 0) {
                Box(
                    Modifier.fillMaxWidth(share.coerceAtLeast(0.04f)).fillMaxHeight().clip(CircleShape)
                        .background(spot.sleepStage(stage))
                )
            }
        }
    }
}

/** The last seven nights as thin capsules against the goal line; nights with nothing recorded stay as stubs. */
@Composable
private fun WeekCard(nights: List<SleepNight>, today: LocalDate, goalMin: Int) {
    val spot = LocalSpotlight.current
    val days = (NIGHT_CHART_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val asleepByDate = nights.associate { it.date to it.asleepMin }
    val recorded = days.mapNotNull { asleepByDate[it]?.takeIf { m -> m > 0 } }
    val top = maxOf(recorded.maxOrNull() ?: 0, goalMin * 5 / 4).toFloat()
    val bar = spot.sleepStage(SleepStage.LIGHT)
    val description = days.joinToString(prefix = "Last 7 nights: ") { day ->
        val name = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        "$name ${asleepByDate[day]?.let { formatDuration(it) } ?: "no sleep recorded"}"
    }
    SpotCard(
        "Last 7 nights",
        Modifier.fillMaxWidth(),
        trailing = { Text("Goal ${compactDuration(goalMin)}", style = SpotType.foot, color = spot.muted) }
    ) {
        val debt = remember(nights, today, goalMin) { sleepDebt(nights, today, goalMin) }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Average", style = SpotType.foot, color = spot.muted)
                SpotValue(if (recorded.isEmpty()) "–" else shortDuration(recorded.sum() / recorded.size))
            }
            Column(Modifier.weight(1f)) {
                Text("Sleep debt", style = SpotType.foot, color = spot.muted)
                SpotValue(
                    when {
                        debt.nights == 0 -> "–"
                        debt.debtMin == 0 -> "None"
                        else -> shortDuration(debt.debtMin)
                    }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = description }) {
            val slot = size.width / days.size
            val barW = 10.dp.toPx()
            val stubH = 4.dp.toPx()
            val goalY = size.height * (1f - goalMin / top)
            days.forEachIndexed { i, day ->
                val x = slot * i + (slot - barW) / 2
                val minutes = asleepByDate[day] ?: 0
                val h = if (minutes > 0) (size.height * minutes / top).coerceAtLeast(barW) else stubH
                drawRoundRect(
                    if (minutes > 0) bar else spot.tile,
                    Offset(x, size.height - h),
                    Size(barW, h),
                    CornerRadius(barW / 2, barW / 2)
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
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, day ->
                val minutes = asleepByDate[day]
                val latest = i == days.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = SpotType.foot.copy(fontWeight = if (latest) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (latest) spot.text else spot.muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        if (minutes == null) "–" else String.format(Locale.getDefault(), "%.1f", minutes / 60f),
                        style = SpotType.foot,
                        color = if (minutes == null) spot.muted else spot.text,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** When you usually sleep, how much it moves, the weekend shift and a bedtime that fits the goal. */
@Composable
private fun BodyClockCard(nights: List<SleepNight>, today: LocalDate, goalMin: Int) {
    val spot = LocalSpotlight.current
    val clock = remember(nights, today, goalMin) { bodyClock(nights, today, goalMin) }
    val format = clockFormat()
    fun at(minutes: Int) = LocalTime.of(minutes / 60, minutes % 60).format(format)
    SpotCard("Body clock", Modifier.fillMaxWidth(), trailing = { Text("Last 14 days", style = SpotType.foot, color = spot.muted) }) {
        if (clock == null) {
            Text("Needs 3 nights", style = SpotType.label, color = spot.muted)
            return@SpotCard
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("Bedtime" to at(clock.bedtimeMin), "Wake" to at(clock.wakeMin), "Drift" to "±${clock.driftMin}m").forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = SpotType.foot, color = spot.muted, maxLines = 1)
                    FitText(value, style = SpotType.value.copy(fontSize = 22.sp, lineHeight = 28.sp), color = spot.text)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        ClockTimeline(clock.bedtimeMin, clock.wakeMin, clock.driftMin, clock.suggestedBedtimeMin)
        Spacer(Modifier.height(12.dp))
        val shift = clock.weekendShiftMin
        val lines = listOfNotNull(
            when {
                shift == null -> null
                kotlin.math.abs(shift) < 20 -> null
                shift > 0 -> "Weekends ${shortDuration(shift)} later"
                else -> "Weekends ${shortDuration(-shift)} earlier"
            },
            "Bed by ${at(clock.suggestedBedtimeMin)}"
        )
        lines.forEachIndexed { i, line ->
            if (i > 0) Spacer(Modifier.height(6.dp))
            Text(line, style = SpotType.label, color = spot.muted)
        }
    }
}

private fun plural(n: Int) = if (n == 1) "" else "s"

/** Tags for the latest night, so later nights can be compared with and without them. */
@Composable
private fun TagNightCard(night: SleepNight, tagged: Set<String>, onToggle: (LocalDate, String) -> Unit) {
    val spot = LocalSpotlight.current
    SpotCard("Tag this night", Modifier.fillMaxWidth()) {
        Text("Tags", style = SpotType.label, color = spot.muted)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SLEEP_TAGS.forEach { tag ->
                val on = tag in tagged
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(if (on) spot.selected else spot.tile)
                        .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle(night.date, tag) })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (on) "✓ $tag" else tag,
                        style = SpotType.strong,
                        color = if (on) spot.onSelected else spot.text,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** How tagged nights compare with the others, once there are enough of both. */
@Composable
private fun ExperimentsCard(nights: List<SleepNight>, tags: Map<LocalDate, Set<String>>) {
    val spot = LocalSpotlight.current
    val effects = remember(nights, tags) { tagEffects(nights, tags) }
    SpotCard("What affects your sleep", Modifier.fillMaxWidth(), trailing = { Text("Last 30 days", style = SpotType.foot, color = spot.muted) }) {
        if (effects.isEmpty()) {
            Text("Tag nights to compare", style = SpotType.label, color = spot.muted)
            return@SpotCard
        }
        effects.forEachIndexed { i, e ->
            if (i > 0) Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Column(Modifier.weight(1f)) {
                    Text(e.tag, style = SpotType.strong.copy(fontSize = 15.sp), color = spot.text, maxLines = 1)
                    Text(
                        if (e.comparable) {
                            "${shortDuration(e.taggedAvgMin)} on ${e.taggedNights} tagged nights, ${shortDuration(e.otherAvgMin)} on ${e.otherNights} others"
                        } else {
                            val more = (TagEffect.MIN_COMPARE_NIGHTS - e.taggedNights).coerceAtLeast(0)
                            if (more > 0) "Tag $more more night${plural(more)} to compare"
                            else "Needs ${TagEffect.MIN_COMPARE_NIGHTS} untagged nights to compare"
                        },
                        style = SpotType.foot.copy(fontSize = 12.sp),
                        color = spot.muted
                    )
                }
                if (!e.comparable) {
                    val have = minOf(e.taggedNights, TagEffect.MIN_COMPARE_NIGHTS)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(TagEffect.MIN_COMPARE_NIGHTS) { i ->
                            Box(
                                Modifier.size(width = 6.dp, height = 22.dp).clip(CircleShape)
                                    .background(if (i < have) spot.accentInk else spot.tile)
                            )
                        }
                    }
                }
                if (e.comparable) {
                    val d = e.differenceMin
                    Text(
                        when {
                            kotlin.math.abs(d) < 10 -> "No change"
                            d > 0 -> "+${shortDuration(d)}"
                            else -> "−${shortDuration(-d)}"
                        },
                        style = SpotType.strong,
                        color = spot.text,
                        maxLines = 1,
                        modifier = Modifier.clip(CircleShape).background(spot.tile).padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

/** Minutes after midnight on an axis that runs from noon to noon, so a night is one unbroken stretch. */
private fun noonAxis(minutes: Int): Int = if (minutes < 12 * 60) minutes + 24 * 60 else minutes

private const val AXIS_FROM = 18 * 60
private const val AXIS_TO = 36 * 60

/**
 * The usual night on an 18:00 to 12:00 line: the sleep window, a faint band for how far it drifts, and a tick
 * at the suggested bedtime.
 */
@Composable
private fun ClockTimeline(bedMin: Int, wakeMin: Int, driftMin: Int, suggestedMin: Int) {
    val spot = LocalSpotlight.current
    val is24h = LocalIs24Hour.current
    val measurer = rememberTextMeasurer()
    val tickStyle = SpotType.foot.copy(color = spot.muted)
    val window = spot.sleepStage(SleepStage.LIGHT)
    val format = clockFormat()
    fun at(m: Int) = LocalTime.of(m / 60, m % 60).format(format)
    val description = "Usual sleep from ${at(bedMin)} to ${at(wakeMin)}, give or take $driftMin minutes; suggested bedtime ${at(suggestedMin)}"
    Canvas(Modifier.fillMaxWidth().height(52.dp).semantics { contentDescription = description }) {
        fun x(m: Int) = size.width * ((noonAxis(m) - AXIS_FROM).toFloat() / (AXIS_TO - AXIS_FROM)).coerceIn(0f, 1f)
        val trackH = 12.dp.toPx()
        val top = 8.dp.toPx()
        val r = CornerRadius(trackH / 2, trackH / 2)
        drawRoundRect(spot.tile, Offset(0f, top), Size(size.width, trackH), r)
        val bed = x(bedMin)
        val wake = x(wakeMin)
        val driftPx = size.width * driftMin / (AXIS_TO - AXIS_FROM).toFloat()
        drawRoundRect(window.copy(alpha = 0.35f), Offset((bed - driftPx).coerceAtLeast(0f), top), Size((wake - bed + 2 * driftPx).coerceAtMost(size.width), trackH), r)
        drawRoundRect(window, Offset(bed, top), Size((wake - bed).coerceAtLeast(trackH), trackH), r)
        val tick = x(suggestedMin)
        drawRoundRect(spot.text, Offset(tick - 1.5.dp.toPx(), top - 5.dp.toPx()), Size(3.dp.toPx(), trackH + 10.dp.toPx()), CornerRadius(2.dp.toPx()))
        listOf(18, 0, 6, 12).forEach { h ->
            val layout = measurer.measure(hourLabel(h, is24h), tickStyle)
            val cx = x(h * 60).let { if (h == 12) size.width else it }
            val lx = (cx - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
            drawText(layout, topLeft = Offset(lx, top + trackH + 10.dp.toPx()))
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(window))
        Text(" Usual sleep", style = SpotType.foot, color = spot.muted)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(width = 3.dp, height = 12.dp).clip(CircleShape).background(spot.text))
        Text("  Suggested bedtime", style = SpotType.foot, color = spot.muted)
    }
}
