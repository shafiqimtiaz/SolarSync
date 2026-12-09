package com.solarsync.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.solarsync.app.domain.HrZone
import com.solarsync.app.domain.monthGrid
import com.solarsync.app.domain.zoneBpmRange
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SolarOrange
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

fun zoneColor(zone: HrZone): Color = when (zone) {
    HrZone.LIGHT -> BatteryColor
    HrZone.MODERATE -> ActiveColor
    HrZone.HARD -> SolarOrange
    HrZone.VERY_HARD -> HeartColor
    HrZone.MAX -> Color(0xFFD946A8)
}

/** One horizontal bar per heart-rate zone with the minutes spent in it. */
@Composable
fun ZoneBars(minutes: Map<HrZone, Int>, maxHr: Int, modifier: Modifier = Modifier) {
    val longest = (minutes.values.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HrZone.entries.forEach { zone ->
            val value = minutes[zone] ?: 0
            val (from, to) = zoneBpmRange(zone, maxHr)
            val color = zoneColor(zone)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.width(104.dp)) {
                    Text(zone.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = if (to == null) "$from+ bpm" else "$from–$to bpm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.14f))
                ) {
                    if (value > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(value / longest.toFloat())
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(color)
                        )
                    }
                }
                Text(
                    text = "$value min",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(64.dp)
                )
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
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = SolarOrange.copy(alpha = if (isFuture) 0.06f else 0.16f)
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(enabled = !isFuture, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            val p = progress?.coerceIn(0f, 1f) ?: 0f
            if (p > 0f) {
                drawArc(
                    SolarOrange, -90f, (360f * p).coerceAtLeast(6f), false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium),
            color = when {
                isToday -> SolarOrange
                isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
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
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (date != null) {
                            DayRing(
                                date = date,
                                progress = progressByDate[date],
                                isToday = date == today,
                                isFuture = date.isAfter(today),
                                onClick = { onDayClick(date) }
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
