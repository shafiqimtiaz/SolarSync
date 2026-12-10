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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.solarsync.app.ui.theme.CardPaper
import com.solarsync.app.ui.theme.Ink
import com.solarsync.app.ui.theme.Paper
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Flat sky colours for the Today hero; [rays] is the sunburst tone and [ink] the text colour on top. */
enum class DayPhase(val sky: Color, val rays: Color, val ink: Color) {
    Dawn(Color(0xFFFFB199), Color(0xFFFF9C80), Ink),
    Day(Color(0xFFFFD23F), Color(0xFFFFC414), Ink),
    Dusk(Color(0xFFFF8C4B), Color(0xFFFF7A35), Ink),
    Night(Color(0xFF3B2F8F), Color(0xFF4A3DA6), Paper)
}

/** Text colour for anything drawn on the hero sky. */
val LocalHeroInk = staticCompositionLocalOf { Ink }

/** Sunburst colour for whatever sits at the centre of the hero (the steps ring). */
val LocalHeroRays = staticCompositionLocalOf { Color.Transparent }

private val WAVE_HEIGHT = 10.dp
private const val WAVES = 7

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
    val ink = MaterialTheme.colorScheme.outline
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                // The sky ends in a hand-drawn wave with an ink line along it.
                val amp = WAVE_HEIGHT.toPx() / 2f
                val wave = Path().apply {
                    val mid = size.height - amp * 2f
                    val half = size.width / (WAVES * 2)
                    moveTo(0f, mid)
                    for (j in 0 until WAVES * 2) {
                        val x = j * half
                        val sign = if (j % 2 == 0) 1f else -1f
                        quadraticTo(x + half / 2f, mid + sign * 2f * amp, x + half, mid)
                    }
                }
                val sky = Path().apply {
                    addPath(wave)
                    lineTo(size.width, 0f)
                    lineTo(0f, 0f)
                    close()
                }
                val line = Stroke(width = PopBorder.toPx())
                onDrawBehind {
                    drawPath(sky, phase.sky)
                    drawPath(wave, ink.copy(alpha = 0.6f), style = line)
                }
            }
            .statusBarsPadding()
            .padding(horizontal = ScreenGutter)
            .padding(top = 14.dp, bottom = 8.dp + WAVE_HEIGHT)
    ) {
        CompositionLocalProvider(LocalHeroInk provides phase.ink, LocalHeroRays provides phase.rays) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)),
                    style = MaterialTheme.typography.displaySmall,
                    color = phase.ink
                )
                Text(
                    text = date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)),
                    style = MaterialTheme.typography.titleMedium,
                    color = phase.ink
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
    Surface(
        shape = CircleShape,
        color = CardPaper,
        border = BorderStroke(PopBorder, Ink.copy(alpha = 0.12f)),
        modifier = modifier
            .minimumInteractiveComponentSize() // 48 dp touch target around the 36 dp pill
            .popShadow(CircleShape, PopShadow, Ink.copy(alpha = 0.12f))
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
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (batteryPercent != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 12.dp)
                        .background(Ink.copy(alpha = 0.3f))
                )
                Spacer(Modifier.width(10.dp))
                BatteryGlyph(percent = batteryPercent, color = Ink)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$batteryPercent%",
                    style = MaterialTheme.typography.labelLarge,
                    color = Ink
                )
            }
        }
    }
}
