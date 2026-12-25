package com.solarsync.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.SpotlightPalette

/** A watch waiting to pair: a round graphite case on its strap, the accent ringing a Bluetooth mark, on a quiet disc. */
@Composable
fun WatchIllustration(modifier: Modifier = Modifier, size: Dp = 180.dp) {
    val spot = LocalSpotlight.current
    // The case stays graphite in both themes, like the tab bar, so what is on it takes the dark palette.
    val face = SpotlightPalette.Dark
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val unit = this.size.minDimension
            drawCircle(spot.card, radius = unit / 2)
            drawRoundRect(spot.tile, Offset(unit * 0.36f, unit * 0.05f), Size(unit * 0.28f, unit * 0.9f), CornerRadius(unit * 0.09f))
            drawCircle(face.navMuted, radius = unit * 0.036f, center = Offset(unit * 0.772f, unit / 2))
            drawCircle(face.tile, radius = unit * 0.29f)
            drawCircle(spot.navBar, radius = unit * 0.28f)
            drawCircle(face.ground, radius = unit * 0.245f)

            val r = unit * 0.15f
            val topLeft = Offset(unit / 2 - r, unit / 2 - r)
            val arc = Size(r * 2, r * 2)
            val stroke = Stroke(unit * 0.032f, cap = StrokeCap.Round)
            drawArc(face.tile, 0f, 360f, false, topLeft, arc, style = stroke)
            drawArc(spot.navAccent, -90f, 270f, false, topLeft, arc, style = stroke)
        }
        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = spot.navAccent, modifier = Modifier.size(size * 0.15f))
    }
}
