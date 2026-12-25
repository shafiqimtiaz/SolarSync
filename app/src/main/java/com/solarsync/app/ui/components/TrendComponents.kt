package com.solarsync.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.solarsync.app.domain.HrZone
import com.solarsync.app.domain.monthGrid
import com.solarsync.app.domain.zoneBpmRange
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.SpotlightPalette
import com.solarsync.app.ui.theme.StepsColor
import androidx.compose.runtime.ReadOnlyComposable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cool to hot: blue, green, amber, orange, red. Each reads 3:1 on a card in both themes. */
fun SpotlightPalette.hrZone(zone: HrZone): Color = when (zone) {
    HrZone.LIGHT -> if (dark) Color(0xFF4DA3FF) else Color(0xFF1D6FD0)
    HrZone.MODERATE -> live
    HrZone.HARD -> warn
    HrZone.VERY_HARD -> active
    HrZone.MAX -> heart
}

@Composable
@ReadOnlyComposable
fun zoneColor(zone: HrZone): Color = LocalSpotlight.current.hrZone(zone)

/** One stacked bar with each zone's share of the time, then a row per zone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoneBars(minutes: Map<HrZone, Int>, maxHr: Int, modifier: Modifier = Modifier) {
    val spot = LocalSpotlight.current
    val spent = HrZone.entries.filter { (minutes[it] ?: 0) > 0 }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val summary = if (spent.isEmpty()) "No time in any zone" else spent.joinToString { "${it.label} ${minutes[it]} minutes" }
        Row(
            Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(10.dp)).semantics { contentDescription = summary },
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (spent.isEmpty()) Box(Modifier.fillMaxSize().background(spot.tile))
            spent.forEach { zone ->
                Box(Modifier.weight(minutes.getValue(zone).toFloat()).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(spot.hrZone(zone)))
            }
        }
        HrZone.entries.forEach { zone ->
            val value = minutes[zone] ?: 0
            val (from, to) = zoneBpmRange(zone, maxHr)
            val textColor = if (value > 0) spot.text else spot.muted
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(spot.hrZone(zone)))
                Spacer(Modifier.width(10.dp))
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(zone.label, style = SpotType.strong, color = textColor, modifier = Modifier.alignByBaseline())
                    Text(
                        if (to == null) "$from+" else "$from–$to",
                        style = SpotType.foot,
                        color = spot.muted,
                        modifier = Modifier.alignByBaseline()
                    )
                }
                Text("$value min", style = SpotType.strong, color = textColor, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** Previous / next arrows around a title, e.g. for choosing a day or a month. */
@Composable
fun StepperHeader(
    title: String,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    // Outside a card nothing sets a content colour, and Material's default is black.
    val arrows = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null, colors = arrows) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null, colors = arrows) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next")
        }
    }
}

/** A day number inside a ring that fills as the step goal is reached. */
@Composable
private fun DayRing(
    date: LocalDate,
    progress: Float?,
    isToday: Boolean,
    isFuture: Boolean,
    modifier: Modifier = Modifier
) {
    val ring = StepsColor
    val spot = LocalSpotlight.current
    val track = spot.tile
    val noData = progress == null && !isFuture
    val description = if (progress == null) "Day ${date.dayOfMonth}${if (noData) ", no data" else ""}" else "Day ${date.dayOfMonth}, ${(progress.coerceAtLeast(0f) * 100).toInt()}% of step goal"
    Box(
        modifier = modifier.size(42.dp).semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Today is a filled disc inside its ring.
            if (isToday) drawCircle(spot.selected, radius = size.minDimension / 2 - 6.dp.toPx())
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            when {
                isFuture -> Unit
                // No row for this day: a thin dashed outline, so it reads differently from a day with 0 steps.
                noData -> drawArc(
                    spot.muted, 0f, 360f, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke / 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
                )
                else -> drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            }
            val p = progress?.coerceIn(0f, 1f) ?: 0f
            if (p > 0f) {
                drawArc(
                    ring, -90f, (360f * p).coerceAtLeast(6f), false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium),
            color = when {
                isToday -> spot.onSelected
                isFuture || noData -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

/** Month calendar (Monday first) with a step-goal ring on each day. Tap a day to open it. */
@Composable
fun MonthGrid(
    month: YearMonth,
    progressByDate: Map<LocalDate, Float>,
    today: LocalDate,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { initial ->
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        monthGrid(month).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    // The whole 48 dp cell is the touch target; future days are not tappable.
                    val isFuture = date?.isAfter(today) == true
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .then(
                                if (date != null && !isFuture) {
                                    Modifier.clickable(role = Role.Button, onClickLabel = "Open day", onClick = { onDayClick(date) })
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (date != null) {
                            DayRing(
                                date = date,
                                progress = progressByDate[date],
                                isToday = date == today,
                                isFuture = isFuture
                            )
                        } else {
                            Spacer(Modifier.size(42.dp))
                        }
                    }
                }
            }
        }
    }
}

fun monthTitle(month: YearMonth): String =
    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
