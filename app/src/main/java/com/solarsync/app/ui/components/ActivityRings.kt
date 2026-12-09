package com.solarsync.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

data class RingSpec(val progress: Float, val color: Color)

@Composable
fun ActivityRings(
    rings: List<RingSpec>,
    modifier: Modifier = Modifier,
    center: @Composable BoxScope.() -> Unit = {}
) {
    val sweeps = remember(rings.size) { rings.map { Animatable(0f) } }
    rings.forEachIndexed { i, ring ->
        LaunchedEffect(ring.progress) {
            sweeps[i].animateTo(
                ring.progress.coerceIn(0f, 1f),
                tween(durationMillis = 1100 + i * 150, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.066f
            val gap = size.minDimension * 0.024f
            rings.forEachIndexed { i, ring ->
                val inset = stroke / 2f + i * (stroke + gap)
                val diameter = size.minDimension - 2 * inset
                val topLeft = Offset(inset, inset)
                val arcSize = Size(diameter, diameter)
                drawArc(
                    color = ring.color.copy(alpha = 0.18f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
                val sweep = sweeps[i].value * 360f
                if (sweep > 0f || ring.progress > 0f) {
                    drawArc(
                        color = ring.color,
                        startAngle = -90f,
                        sweepAngle = sweep.coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
        }
        center()
    }
}
