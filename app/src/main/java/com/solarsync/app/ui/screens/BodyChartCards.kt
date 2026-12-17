package com.solarsync.app.ui.screens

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

private const val AXIS_FROM = 18 * 60
private const val AXIS_TO = 36 * 60
private fun fromSix(minutes: Int): Int = if (minutes < 12 * 60) minutes + 24 * 60 else minutes

/**
 * When you sleep: the usual bedtime, wake time and how much they vary, one bar per night from falling asleep to
 * waking on an evening-to-noon axis over the usual window, and a bedtime that fits the goal.
 */
@Composable
fun SleepTimingCard(nights: List<SleepNight>, today: LocalDate, goalMin: Int) {
    val spot = LocalSpotlight.current
    val is24h = LocalIs24Hour.current
    val measurer = rememberTextMeasurer()
    val tickStyle = SpotType.foot.copy(color = spot.muted)
    val windows = remember(nights, today) { sleepWindows(nights, today) }
    val usual = remember(nights, today, goalMin) { bodyClock(nights, today, goalMin) }
    if (windows.isEmpty()) return
    val color = spot.sleepStage(SleepStage.LIGHT)
    val labelFormat = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
    val format = clockFormat()
    fun at(minutes: Int) = LocalTime.of(minutes / 60, minutes % 60).format(format)
    SpotCard("Sleep timing", Modifier.fillMaxWidth(), trailing = { Trailing("Last 14 nights") }) {
        if (usual == null) {
            Text("Usual times after 3 nights", style = SpotType.label, color = spot.muted)
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                listOf("Bedtime" to at(usual.bedtimeMin), "Wake" to at(usual.wakeMin), "Varies" to "±${usual.driftMin}m").forEach { (label, value) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(label, style = SpotType.foot, color = spot.muted, maxLines = 1)
                        FitText(value, style = SpotType.value.copy(fontSize = 22.sp, lineHeight = 28.sp), color = spot.text)
                    }
                }
            }
        }
        val rowH = 12.dp
        val rowGap = 7.dp
        val height = (rowH + rowGap) * windows.size + 22.dp
        Spacer(Modifier.height(12.dp))
        Canvas(
            Modifier.fillMaxWidth().height(height).semantics {
                contentDescription = "Sleep windows for the last ${windows.size} recorded nights" +
                    (usual?.let { ", usually from ${hourLabel(it.bedtimeMin / 60, is24h)} to ${hourLabel(it.wakeMin / 60, is24h)}" } ?: "")
            }
        ) {
            val labelW = 34.dp.toPx()
            val plotW = size.width - labelW
            fun x(m: Int) = labelW + plotW * ((fromSix(m) - AXIS_FROM).toFloat() / (AXIS_TO - AXIS_FROM)).coerceIn(0f, 1f)
            val h = rowH.toPx()
            val step = h + rowGap.toPx()
            val r = CornerRadius(h / 2)
            val bottom = windows.size * step
            usual?.let {
                val left = x(it.bedtimeMin)
                drawRoundRect(color.copy(alpha = 0.16f), Offset(left, -3.dp.toPx()), Size(x(it.wakeMin) - left, bottom + 2.dp.toPx()), CornerRadius(6.dp.toPx()))
            }
            windows.forEachIndexed { i, w ->
                val y = i * step
                val label = measurer.measure(w.date.format(labelFormat), tickStyle)
                drawText(label, topLeft = Offset(0f, y + (h - label.size.height) / 2))
                drawRoundRect(spot.tile, Offset(labelW, y), Size(plotW, h), r)
                val start = x(w.startMin)
                drawRoundRect(color, Offset(start, y), Size((x(w.endMin) - start).coerceAtLeast(h), h), r)
            }
            listOf(18, 0, 6, 12).forEach { hr ->
                val layout = measurer.measure(hourLabel(hr, is24h), tickStyle)
                val cx = if (hr == 12) size.width else x(hr * 60)
                drawText(layout, topLeft = Offset((cx - layout.size.width / 2f).coerceIn(labelW, size.width - layout.size.width), bottom + 4.dp.toPx()))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            LegendDot(color, "Asleep")
            if (usual != null) {
                Spacer(Modifier.width(16.dp))
                LegendDot(color.copy(alpha = 0.3f).compositeOver(spot.card), "Usual window")
            }
        }
        if (usual != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Bed by ${at(usual.suggestedBedtimeMin)} for ${compactDuration(goalMin)} asleep",
                style = SpotType.strong.copy(fontSize = 15.sp),
                color = spot.text
            )
            val shift = usual.weekendShiftMin
            if (shift != null && abs(shift) >= 20) {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (shift > 0) "Weekends ${compactDuration(shift)} later" else "Weekends ${compactDuration(-shift)} earlier",
                    style = SpotType.label,
                    color = spot.muted
                )
            }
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
