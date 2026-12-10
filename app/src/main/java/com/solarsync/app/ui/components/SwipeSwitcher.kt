package com.solarsync.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val SwipeThreshold = 72.dp
private const val DRAG_FOLLOW = 0.25f
private const val EDGE_FOLLOW = 0.08f

/** Which way a finished horizontal drag of [dragPx] moves through the options: 1 next, -1 previous, 0 none. */
internal fun swipeStep(dragPx: Float, thresholdPx: Float, rtl: Boolean): Int {
    val step = when {
        dragPx <= -thresholdPx -> 1
        dragPx >= thresholdPx -> -1
        else -> 0
    }
    return if (rtl) -step else step
}

/**
 * Swipe left for the next of [options], right for the previous one, like tapping the toggle that
 * shows them. The content follows the finger a little. A child that drags sideways itself, such as
 * a chart being scrubbed, keeps its gesture.
 */
@Composable
fun <T> SwipeSwitcher(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val thresholdPx = with(LocalDensity.current) { SwipeThreshold.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val currentOptions by rememberUpdatedState(options)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Box(
        modifier = modifier
            .pointerInput(thresholdPx, rtl) {
                var drag = 0f
                fun settle() {
                    scope.launch { offset.animateTo(0f) }
                }
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        val target = currentOptions.indexOf(currentSelected) + swipeStep(drag, thresholdPx, rtl)
                        val next = currentOptions.getOrNull(target)
                        if (next != null && next != currentSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSelect(next)
                        }
                        settle()
                    },
                    onDragCancel = ::settle,
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        drag += dx
                        val index = currentOptions.indexOf(currentSelected)
                        val towards = currentOptions.getOrNull(index + swipeStep(drag, 0.5f, rtl))
                        val follow = if (towards == null || towards == currentSelected) EDGE_FOLLOW else DRAG_FOLLOW
                        scope.launch { offset.snapTo(drag * follow) }
                    }
                )
            }
            .graphicsLayer { translationX = offset.value },
        content = content
    )
}
