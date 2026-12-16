@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.solarsync.app.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The layout that runs card-to-screen morphs; null outside the nav graph (previews, screenshot tests). */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The enter/exit animation of the nav destination being composed. */
val LocalNavAnimatedScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Ties this element's bounds to the one with the same [key] on the next screen, so a card grows into its screen. */
@Composable
fun Modifier.morphFrom(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedScope.current ?: return this
    return with(shared) {
        this@morphFrom.sharedBounds(
            rememberSharedContentState(key),
            animated,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(26.dp))
        )
    }
}
