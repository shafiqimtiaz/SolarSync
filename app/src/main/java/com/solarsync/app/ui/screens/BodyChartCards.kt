package com.solarsync.app.ui.screens

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarsync.app.domain.ActivityHeatmap
import com.solarsync.app.domain.BatteryDay
import com.solarsync.app.domain.SleepNight
import com.solarsync.app.domain.SleepStage
import com.solarsync.app.domain.WeekdayRhythm
import com.solarsync.app.domain.bodyClock
import com.solarsync.app.domain.compactDuration
import com.solarsync.app.domain.formatCount
import com.solarsync.app.domain.sleepWindows
import com.solarsync.app.ui.LocalIs24Hour
import com.solarsync.app.ui.components.FitText
import com.solarsync.app.ui.components.SpotCard
import com.solarsync.app.ui.components.SpotType
import com.solarsync.app.ui.components.SpotValue
import com.solarsync.app.ui.hourLabel
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.sleepStage
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import com.solarsync.app.ui.clockFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private fun dayName(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL, Locale.getDefault())
private fun dayLetter(day: DayOfWeek) = day.getDisplayName(TextStyle.NARROW, Locale.getDefault())

@Composable
private fun Trailing(text: String) = Text(text, style = SpotType.foot, color = LocalSpotlight.current.muted)

@Composable
private fun LegendDot(color: Color, label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text("  $label", style = SpotType.foot, color = LocalSpotlight.current.muted)
    }
}

/** Average steps by weekday and hour: when in the week you usually move. */
@Composable
fun ActivityHeatmapCard(map: ActivityHeatmap) {
    val spot = LocalSpotlight.current
    val is24h = LocalIs24Hour.current
    val measurer = rememberTextMeasurer()
    val tickStyle = SpotType.foot.copy(color = spot.muted)
    val peak = remember(map) {
        var best = 0 to 0
        map.cells.forEachIndexed { d, row -> row.forEachIndexed { h, v -> if (v > map.cells[best.first][best.second]) best = d to h } }
        best
    }
    val lead = "Busiest: ${dayName(DayOfWeek.of(peak.first + 1))}s around ${LocalTime.of(peak.second, 0).format(clockFormat())}"
    SpotCard("When you move", Modifier.fillMaxWidth(), trailing = { Trailing("Last ${map.days} days") }) {
        Text(lead, style = SpotType.strong, color = spot.text)
        Spacer(Modifier.height(14.dp))
        val max = map.max.coerceAtLeast(1f)
        Canvas(
            Modifier.fillMaxWidth().height(186.dp)
                .semantics { contentDescription = "$lead. Average steps by hour for each weekday over the last ${map.days} days." }
        ) {
            val labelW = 18.dp.toPx()
            val gap = 2.5.dp.toPx()
            val cellW = (size.width - labelW - 23 * gap) / 24
            val cellH = 18.dp.toPx()
            val r = CornerRadius(3.dp.toPx())
            map.cells.forEachIndexed { d, row ->
                val y = d * (cellH + gap * 1.6f)
                val letter = measurer.measure(dayLetter(DayOfWeek.of(d + 1)), tickStyle)
                drawText(letter, topLeft = Offset(0f, y + (cellH - letter.size.height) / 2))
                row.forEachIndexed { h, v ->
                    val share = v / max
                    val color = if (v <= 0f) spot.tile else spot.accentInk.copy(alpha = 0.18f + 0.82f * share).compositeOver(spot.tile)
                    drawRoundRect(color, Offset(labelW + h * (cellW + gap), y), Size(cellW, cellH), r)
                }
            }
            val axisY = 7 * (cellH + gap * 1.6f) + 4.dp.toPx()
            listOf(0, 6, 12, 18).forEach { h ->
                val layout = measurer.measure(hourLabel(h, is24h), tickStyle)
                drawText(layout, topLeft = Offset(labelW + h * (cellW + gap), axisY))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fewer  ", style = SpotType.foot, color = spot.muted)
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { s ->
                Box(
                    Modifier.padding(end = 3.dp).size(14.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (s == 0f) spot.tile else spot.accentInk.copy(alpha = 0.18f + 0.82f * s).compositeOver(spot.tile))
                )
            }
            Text("  More steps", style = SpotType.foot, color = spot.muted)
        }
    }
}

/** Average steps and sleep for each weekday. */
@Composable
fun WeekdayRhythmCard(rhythm: List<WeekdayRhythm>) {
    val spot = LocalSpotlight.current
    val sleepColor = spot.sleepStage(SleepStage.LIGHT)
    val maxSteps = rhythm.maxOf { it.steps ?: 0 }.coerceAtLeast(1)
    val maxSleep = rhythm.maxOf { it.sleepMin ?: 0 }.coerceAtLeast(1)
    val mostSteps = rhythm.filter { it.steps != null }.maxByOrNull { it.steps!! }
    val mostSleep = rhythm.filter { it.sleepMin != null }.maxByOrNull { it.sleepMin!! }
    val lead = listOfNotNull(
        mostSteps?.let { "Most active on ${dayName(it.day)}s" },
        mostSleep?.let { "most sleep before ${dayName(it.day)}s" }
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    SpotCard("Your week", Modifier.fillMaxWidth(), trailing = { Trailing("Last 8 weeks") }) {
        Text(lead, style = SpotType.strong, color = spot.text)
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().semantics {
                contentDescription = "$lead. " + rhythm.joinToString("; ") { r ->
                    "${dayName(r.day)}: ${r.steps?.let { "${formatCount(it)} steps" } ?: "no steps"}, ${r.sleepMin?.let { shortDuration(it) + " asleep" } ?: "no sleep"}"
                }
            },
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            rhythm.forEach { r ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.height(104.dp), verticalAlignment = Alignment.Bottom) {
                        Capsule((r.steps ?: 0).toFloat() / maxSteps, spot.accentInk)
                        Spacer(Modifier.width(3.dp))
                        Capsule((r.sleepMin ?: 0).toFloat() / maxSleep, sleepColor)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(dayLetter(r.day), style = SpotType.foot, color = if (r == mostSteps) spot.text else spot.muted)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row {
            LegendDot(spot.accentInk, "Steps")
            Spacer(Modifier.width(16.dp))
            LegendDot(sleepColor, "Sleep the night before")
        }
    }
}

@Composable
private fun Capsule(share: Float, color: Color) {
    val spot = LocalSpotlight.current
    Box(Modifier.width(9.dp).fillMaxHeight().clip(CircleShape).background(spot.tile), contentAlignment = Alignment.BottomCenter) {
        if (share > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(share.coerceIn(0.1f, 1f)).clip(CircleShape).background(color))
    }
}

private fun fromSix(minutes: Int): Int = if (minutes < 12 * 60) minutes + 24 * 60 else minutes

/**
 * When you sleep: one bar per night from falling asleep to waking over the usual
 * window with its bedtime and wake time, how much they vary, and a bedtime that fits the goal.
 */
@Composable
fun SleepTimingCard(nights: List<SleepNight>, today: LocalDate, goalMin: Int) {
    val spot = LocalSpotlight.current
    val is24h = LocalIs24Hour.current
    val measurer = rememberTextMeasurer()
    val tickStyle = SpotType.foot.copy(color = spot.muted)
    val edgeStyle = SpotType.strong.copy(color = spot.text)
    val windows = remember(nights, today) { sleepWindows(nights, today) }
    val usual = remember(nights, today, goalMin) { bodyClock(nights, today, goalMin) }
    if (windows.isEmpty()) return
    val color = spot.sleepStage(SleepStage.LIGHT)
    val labelFormat = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
    val format = clockFormat()
    fun at(minutes: Int) = LocalTime.of(minutes / 60, minutes % 60).format(format)
    SpotCard("Timing", Modifier.fillMaxWidth(), trailing = usual?.let { { Text("±${it.driftMin}m", style = SpotType.strong, color = spot.text) } }) {
        val rowH = 12.dp
        // Room for the day names at large font sizes.
        val pitch = with(LocalDensity.current) { 18.sp.toDp() }.coerceAtLeast(20.dp)
        val top = 8.dp
        val axisH = with(LocalDensity.current) { 18.sp.toDp() } + 8.dp
        val description = "Sleep windows for the last ${windows.size} recorded nights" + (usual?.let {
            ", usually from ${at(it.bedtimeMin)} to ${at(it.wakeMin)}, varying by ${it.driftMin} minutes"
        } ?: "")
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier.fillMaxWidth().height(top + pitch * windows.size + axisH)
                .semantics { contentDescription = description }
        ) {
            val labels = windows.map { measurer.measure(it.date.format(labelFormat), tickStyle) }
            val labelW = labels.maxOf { it.size.width } + 10.dp.toPx()
            val plotW = size.width - labelW
            // The axis fits the recorded nights, to the whole hour with an hour to spare.
            val from = (windows.minOf { fromSix(it.startMin) } / 60 - 1) * 60
            val to = (windows.maxOf { fromSix(it.endMin) } / 60 + 2) * 60
            fun x(m: Int) = labelW + plotW * ((fromSix(m) - from).toFloat() / (to - from)).coerceIn(0f, 1f)
            val h = rowH.toPx()
            val step = pitch.toPx()
            val r = CornerRadius(h / 2)
            val bottom = top.toPx() + windows.size * step
            usual?.let {
                val corner = CornerRadius(10.dp.toPx())
                val at = Offset(x(it.bedtimeMin), 0f)
                val band = Size(x(it.wakeMin) - at.x, bottom)
                drawRoundRect(spot.tile, at, band, corner)
                drawRoundRect(spot.muted, at, band, corner, style = Stroke(1.dp.toPx()))
            }
            windows.forEachIndexed { i, w ->
                val y = top.toPx() + i * step
                drawText(labels[i], topLeft = Offset(0f, y + (h - labels[i].size.height) / 2))
                val start = x(w.startMin)
                drawRoundRect(color, Offset(start, y), Size((x(w.endMin) - start).coerceAtLeast(h), h), r)
            }
            val axisY = bottom + 6.dp.toPx()
            if (usual != null) {
                // The window's own times are the axis.
                val bed = measurer.measure(at(usual.bedtimeMin), edgeStyle)
                val wake = measurer.measure(at(usual.wakeMin), edgeStyle)
                val bedX = (x(usual.bedtimeMin) - bed.size.width / 2f).coerceIn(0f, size.width - bed.size.width - wake.size.width - 8.dp.toPx())
                val wakeX = (x(usual.wakeMin) - wake.size.width / 2f).coerceIn(bedX + bed.size.width + 8.dp.toPx(), size.width - wake.size.width)
                drawText(bed, topLeft = Offset(bedX, axisY))
                drawText(wake, topLeft = Offset(wakeX, axisY))
            } else {
                val first = measurer.measure(hourLabel(from / 60 % 24, is24h), tickStyle)
                val last = measurer.measure(hourLabel(to / 60 % 24, is24h), tickStyle)
                drawText(first, topLeft = Offset(labelW, axisY))
                drawText(last, topLeft = Offset(size.width - last.size.width, axisY))
            }
        }
        Spacer(Modifier.height(10.dp))
        if (usual == null) {
            Text("Usual times after 3 nights", style = SpotType.foot, color = spot.muted)
        } else {
            val shift = usual.weekendShiftMin?.takeIf { abs(it) >= 20 }
            val weekends = shift?.let { " · weekends ${if (it > 0) "+" else "−"}${compactDuration(abs(it))}" }.orEmpty()
            Text("Bed by ${at(usual.suggestedBedtimeMin)}$weekends", style = SpotType.strong, color = spot.text)
        }
    }
}

/** Battery gained and used per day: how well the sun keeps up. */
@Composable
fun BatteryDaysCard(days: List<BatteryDay>) {
    val spot = LocalSpotlight.current
    val gained = days.sumOf { it.gained }
    val used = days.sumOf { it.used }
    val top = days.maxOf { maxOf(it.gained, it.used) }.coerceAtLeast(1)
    val labelFormat = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    SpotCard("Charging and use", Modifier.fillMaxWidth(), trailing = { Trailing("Last ${days.size} days") }) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Gained", style = SpotType.foot, color = spot.muted)
                SpotValue("$gained", unit = "%")
            }
            Column(Modifier.weight(1f)) {
                Text("Used", style = SpotType.foot, color = spot.muted)
                SpotValue("$used", unit = "%")
            }
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            Modifier.fillMaxWidth().height(120.dp)
                .semantics { contentDescription = "Battery over the last ${days.size} days: gained $gained points, used $used points" }
        ) {
            val slot = size.width / days.size
            val barW = (slot * 0.5f).coerceAtMost(10.dp.toPx())
            val mid = size.height / 2
            val half = mid - 3.dp.toPx()
            val r = CornerRadius(barW / 2)
            drawRect(spot.tile, Offset(0f, mid - 0.5.dp.toPx()), Size(size.width, 1.dp.toPx()))
            days.forEachIndexed { i, d ->
                val cx = slot * i + slot / 2 - barW / 2
                if (d.gained > 0) {
                    val hgt = (half * d.gained / top).coerceAtLeast(barW)
                    drawRoundRect(spot.accentInk, Offset(cx, mid - 2.dp.toPx() - hgt), Size(barW, hgt), r)
                }
                if (d.used > 0) {
                    val hgt = (half * d.used / top).coerceAtLeast(barW)
                    drawRoundRect(spot.muted, Offset(cx, mid + 2.dp.toPx()), Size(barW, hgt), r)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(days.first().date.format(labelFormat), style = SpotType.foot, color = spot.muted, modifier = Modifier.weight(1f))
            Text(days.last().date.format(labelFormat), style = SpotType.foot, color = spot.muted)
        }
        Spacer(Modifier.height(10.dp))
        Row {
            LegendDot(spot.accentInk, "Gained")
            Spacer(Modifier.width(16.dp))
            LegendDot(spot.muted, "Used")
        }
    }
}
