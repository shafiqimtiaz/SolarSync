package com.solarsync.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DayPhase(val top: Color, val mid: Color, val glow: Color) {
    Dawn(Color(0xFFC4516F), Color(0xFF5E2A4B), Color(0xFFFFC38A)),
    Day(Color(0xFFB85A14), Color(0xFF6E3513), Color(0xFFFFE08A)),
    Dusk(Color(0xFFBC4F26), Color(0xFF3F2766), Color(0xFFFFA06B)),
    Night(Color(0xFF232A78), Color(0xFF111641), Color(0xFFB8C7FF))
}

fun dayPhaseFor(hour: Int): DayPhase = when (hour) {
    in 5..9 -> DayPhase.Dawn
    in 10..16 -> DayPhase.Day
    in 17..19 -> DayPhase.Dusk
    else -> DayPhase.Night
}

fun greetingFor(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

@Composable
fun SolarHero(
    hour: Int,
    date: LocalDate,
    modifier: Modifier = Modifier,
    topActions: @Composable RowScope.() -> Unit = {},
    chip: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val phase = dayPhaseFor(hour)
    val background = MaterialTheme.colorScheme.background
    val skyBrush = remember(phase, background) { Brush.verticalGradient(listOf(phase.top, phase.mid, background)) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(skyBrush)
            .drawWithCache {
                // A static glow: built once per size, never animated.
                val radius = size.width * 0.55f
                val center = Offset(size.width * 0.92f, size.height * 0.04f)
                val glow = Brush.radialGradient(
                    colors = listOf(phase.glow.copy(alpha = 0.55f), phase.glow.copy(alpha = 0f)),
                    center = center,
                    radius = radius
                )
                onDrawBehind { drawCircle(brush = glow, radius = radius, center = center) }
            }
            .statusBarsPadding()
            .padding(horizontal = ScreenGutter)
            .padding(top = 14.dp, bottom = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = greetingFor(hour),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Text(
                    text = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
            topActions()
        }
        Spacer(Modifier.height(14.dp))
        chip()
        content()
    }
}

@Composable
fun ConnectionChip(
    statusColor: Color,
    label: String,
    batteryPercent: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
            .minimumInteractiveComponentSize() // 48 dp touch target around the 36 dp pill
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (batteryPercent != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 12.dp)
                        .background(Color.White.copy(alpha = 0.3f))
                )
                Spacer(Modifier.width(10.dp))
                BatteryGlyph(percent = batteryPercent, color = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$batteryPercent%",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }
        }
    }
}
