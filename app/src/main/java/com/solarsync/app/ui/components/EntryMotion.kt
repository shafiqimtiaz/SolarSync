@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.solarsync.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

const val ENTRY_MS = 900

/**
 * False on the very first frame a screen shows, true from then on. Saved with the screen, so coming back to it
 * (or scrolling a list item back in) never replays an entry animation.
 */
@Composable
fun rememberEntered(): Boolean {
    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    return entered
}

/** [target] counted up from zero the first time it shows; later changes count from the old value. */
@Composable
fun countUp(target: Int): Int {
    val entered = rememberEntered()
    val value by animateIntAsState(
        targetValue = if (entered) target else 0,
        animationSpec = tween(ENTRY_MS, easing = FastOutSlowInEasing),
        label = "countUp"
    )
    return value
}

/** Fades the element in while it rises 24 dp, [index] × 70 ms after the screen first shows. */
@Composable
fun Modifier.riseIn(index: Int): Modifier {
    var shown by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!shown) {
            delay(index * 70L)
            progress.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            shown = true
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 24.dp.toPx()
    }
}

/** A lazy-list item fades in, springs to its new place and fades out on the expressive motion scheme. */
@Composable
fun LazyItemScope.listMotion(): Modifier {
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec()
    )
}

/**
 * Rounded corners as a percent of the shorter side, sprung with a visible overshoot when [selected]
 * flips, so a picked item morphs between a pill and a rounded square.
 */
@Composable
fun morphShape(selected: Boolean, selectedPercent: Float, restPercent: Float): Shape {
    val percent by animateFloatAsState(
        if (selected) selectedPercent else restPercent,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
        label = "corner"
    )
    return RoundedCornerShape(percent.roundToInt().coerceIn(0, 50))
}

/** Squashes the element while [interaction] is pressed and springs it back with a small bounce. */
@Composable
fun Modifier.squish(interaction: InteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.9f else 1f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
        label = "squish"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
