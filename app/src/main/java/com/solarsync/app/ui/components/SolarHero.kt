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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import com.solarsync.app.ui.theme.BatteryColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The light that glows from the top of the Today hero, by time of day. */
enum class DayPhase(val glow: Color) {
    Dawn(Color(0xFFFF8A65)),
    Day(Color(0xFFFFC727)),
    Dusk(Color(0xFFFF6B1A)),
    Night(Color(0xFF6C7BFF))
}

/** Text colour for anything drawn on the hero. */
val LocalHeroInk = staticCompositionLocalOf { Color.Unspecified }

fun dayPhaseFor(hour: Int): DayPhase = when (hour) {
    in 5..9 -> DayPhase.Dawn
    in 10..16 -> DayPhase.Day
    in 17..19 -> DayPhase.Dusk
    else -> DayPhase.Night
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
    val ink = MaterialTheme.colorScheme.onBackground
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                // A soft pool of the time of day's light behind the date and the ring, fading into the background.
                val glow = Brush.radialGradient(
                    colors = listOf(phase.glow.copy(alpha = 0.28f), phase.glow.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.width * 0.75f
                )
                onDrawBehind { drawRect(glow) }
            }
            .statusBarsPadding()
            .padding(horizontal = ScreenGutter)
            .padding(top = 14.dp, bottom = 8.dp)
    ) {
        CompositionLocalProvider(LocalHeroInk provides ink) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Today",
                    style = MaterialTheme.typography.displaySmall,
                    color = ink
                )
            }
            topActions()
        }
        Spacer(Modifier.height(14.dp))
        chip()
        content()
        }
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
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(PopBorder, MaterialTheme.colorScheme.outline),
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
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (batteryPercent != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 12.dp)
                        .background(ink.copy(alpha = 0.3f))
                )
                Spacer(Modifier.width(10.dp))
                BatteryGlyph(percent = batteryPercent, color = BatteryColor)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$batteryPercent%",
                    style = MaterialTheme.typography.labelLarge,
                    color = ink
                )
            }
        }
    }
}
