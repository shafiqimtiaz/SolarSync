package com.solarsync.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Immutable
data class RingSpec(val progress: Float, val color: Color)

private const val RING_ANIMATION_MS = 600

/**
 * Concentric progress rings. A ring is drawn straight at its value when first shown and only animates
 * (600 ms, standard easing) when the value later changes; navigating back never replays an entry animation.
 */
@Composable
fun ActivityRings(
    rings: List<RingSpec>,
    modifier: Modifier = Modifier,
    /** What a screen reader says for the whole ring group. */
    description: String? = null,
    center: @Composable BoxScope.() -> Unit = {}
) {
    // animateFloatAsState starts at its target, so the first frame is already final.
    val sweeps = rings.map { ring ->
        animateFloatAsState(
            targetValue = ring.progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            animationSpec = tween(durationMillis = RING_ANIMATION_MS, easing = FastOutSlowInEasing),
            label = "ring"
        )
    }
    val semanticsModifier = if (description != null) {
        Modifier.semantics(mergeDescendants = true) { contentDescription = description }
    } else {
        Modifier
    }

    Box(modifier = modifier.aspectRatio(1f).then(semanticsModifier), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val stroke = size.minDimension * 0.08f
                    val gap = size.minDimension * 0.024f
                    val trackStyle = Stroke(width = stroke)
                    val progressStyle = Stroke(width = stroke, cap = StrokeCap.Round)
                    val full = Size(0f, 0f)
                    val geometry = rings.indices.map { i ->
                        val inset = stroke / 2f + i * (stroke + gap)
                        val diameter = size.minDimension - 2 * inset
                        Offset(inset, inset) to (if (diameter > 0f) Size(diameter, diameter) else full)
                    }
                    val trackColors = rings.map { it.color.copy(alpha = 0.12f) }
                    val glowStyle = Stroke(width = stroke * 1.7f, cap = StrokeCap.Round)
                    onDrawBehind {
                        rings.forEachIndexed { i, ring ->
                            val (topLeft, arcSize) = geometry[i]
                            if (arcSize.width <= 0f) return@forEachIndexed
                            drawArc(trackColors[i], 0f, 360f, false, topLeft, arcSize, style = trackStyle)
                            val progress = sweeps[i].value // read while drawing: only the draw phase re-runs
                            if (progress > 0f) {
                                // A wide, faint copy under the arc reads as a soft glow on dark surfaces.
                                drawArc(
                                    ring.color.copy(alpha = 0.14f), -90f, (progress * 360f).coerceAtLeast(1f), false,
                                    topLeft, arcSize, style = glowStyle
                                )
                                drawArc(
                                    ring.color, -90f, (progress * 360f).coerceAtLeast(1f), false,
                                    topLeft, arcSize, style = progressStyle
                                )
                            }
                        }
                    }
                }
        )
        center()
    }
}
