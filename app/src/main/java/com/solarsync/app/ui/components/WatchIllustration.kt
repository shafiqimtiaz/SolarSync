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
import androidx.compose.ui.graphics.Color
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
            fun block(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
                drawRoundRect(color, Offset(unit * x, unit * y), Size(unit * w, unit * h), CornerRadius(unit * r))

            drawCircle(spot.card, radius = unit / 2)
            block(spot.tile, 0.36f, 0.05f, 0.28f, 0.90f, 0.09f)
            listOf(0.35f, 0.57f).forEach { y -> block(face.navMuted, 0.76f, y, 0.06f, 0.08f, 0.02f) }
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
