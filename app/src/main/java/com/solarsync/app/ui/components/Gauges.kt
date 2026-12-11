package com.solarsync.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private const val ARC_START = 150f
private const val ARC_SWEEP = 240f

/** How far along the gauge [progress] sits, swept up from empty the first time the screen shows. */
@Composable
private fun animatedProgress(progress: Float): Float {
    val entered = rememberEntered()
    val target = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val value by animateFloatAsState(
        targetValue = if (entered) target else 0f,
        animationSpec = tween(ENTRY_MS + 300, easing = FastOutSlowInEasing),
        label = "gauge"
    )
    return value
}

/**
 * A horseshoe gauge open at the bottom: a neutral track, the value's arc in [color] with a white marker at its tip,
 * the number and a label inside, and the scale's ends under the opening. The arc and [value] grow in on entry.
 */
@Composable
fun ArcGauge(
    progress: Float,
    value: String,
    label: String,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    minLabel: String? = null,
    maxLabel: String? = null,
    size: Dp = 220.dp
) {
    val sweep = animatedProgress(progress)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .drawWithCache {
                    val stroke = this.size.minDimension * 0.075f
                    val inset = stroke / 2f + 4.dp.toPx()
                    val arcSize = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
                    val topLeft = Offset(inset, inset)
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    val radius = arcSize.width / 2f
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val tick = stroke * 0.85f
                    onDrawBehind {
                        drawArc(track, ARC_START, ARC_SWEEP, false, topLeft, arcSize, style = style)
                        if (sweep > 0f) {
                            drawArc(color, ARC_START, ARC_SWEEP * sweep, false, topLeft, arcSize, style = style)
                            // The white marker across the arc's tip.
                            val angle = Math.toRadians((ARC_START + ARC_SWEEP * sweep).toDouble())
                            val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                            drawLine(
                                Color.White,
                                center + dir * (radius - tick),
                                center + dir * (radius + tick),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FitText(value, style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (minLabel != null || maxLabel != null) {
            // Under the two ends of the opening.
            Row(modifier = Modifier.width(size * 0.62f).padding(top = 0.dp)) {
                Text(minLabel.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(maxLabel.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * A rounded-square progress gauge: the track runs round a squircle and the value's stroke grows clockwise
 * from the top centre. The number and a label sit inside. Sweeps in on entry.
 */
@Composable
fun SquareGauge(
    progress: Float,
    value: String,
    label: String,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp
) {
    val fill = animatedProgress(progress)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .drawWithCache {
                    val stroke = this.size.minDimension * 0.08f
                    val half = stroke / 2f
                    val w = this.size.width
                    val h = this.size.height
                    val r = w * 0.34f
                    // Clockwise from the top centre, so the stroke starts where a clock hand would.
                    val outline = Path().apply {
                        moveTo(w / 2f, half)
                        lineTo(w - r, half)
                        quadraticTo(w - half, half, w - half, r)
                        lineTo(w - half, h - r)
                        quadraticTo(w - half, h - half, w - r, h - half)
                        lineTo(r, h - half)
                        quadraticTo(half, h - half, half, h - r)
                        lineTo(half, r)
                        quadraticTo(half, half, r, half)
                        close()
                    }
                    val measure = PathMeasure().apply { setPath(outline, false) }
                    val length = measure.length
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    onDrawBehind {
                        drawPath(outline, track, style = Stroke(stroke))
                        if (fill > 0f) {
                            val part = Path()
                            measure.getSegment(0f, length * fill, part, true)
                            drawPath(part, color, style = style)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 20.dp)) {
                FitText(value, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Two to four small figures side by side under a gauge, e.g. Max and Min. */
@Composable
fun GaugeStats(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    SolarCard(modifier = modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            stats.forEach { (title, v) ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}
