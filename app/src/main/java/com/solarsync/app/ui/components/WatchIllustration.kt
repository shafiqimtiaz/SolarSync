package com.solarsync.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.ActiveColor
import com.solarsync.app.ui.theme.HeartColor
import com.solarsync.app.ui.theme.SolarOrange

@Composable
fun WatchIllustration(modifier: Modifier = Modifier, size: Dp = 180.dp) {
    val activeColor = ActiveColor
    val heartColor = HeartColor
    Canvas(modifier = modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val unit = this.size.minDimension

        drawCircle(
            brush = Brush.radialGradient(
                listOf(SolarOrange.copy(alpha = 0.35f), Color.Transparent),
                center = c,
                radius = unit * 0.5f
            ),
            radius = unit * 0.5f,
            center = c
        )

        repeat(12) { i ->
            rotate(i * 30f, pivot = c) {
                drawLine(
                    color = activeColor.copy(alpha = if (i % 2 == 0) 0.65f else 0.35f),
                    start = Offset(c.x, c.y - unit * 0.40f),
                    end = Offset(c.x, c.y - unit * (if (i % 2 == 0) 0.47f else 0.44f)),
                    strokeWidth = unit * 0.017f,
                    cap = StrokeCap.Round
                )
            }
        }

        val strapW = unit * 0.20f
        val strapColor = Color(0xFF2B323D)
        drawRoundRect(
            strapColor,
            topLeft = Offset(c.x - strapW / 2, c.y - unit * 0.36f),
            size = Size(strapW, unit * 0.72f),
            cornerRadius = CornerRadius(unit * 0.05f)
        )

        val bodyW = unit * 0.34f
        val bodyH = unit * 0.40f
        val bodyTL = Offset(c.x - bodyW / 2, c.y - bodyH / 2)
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF3A4350), Color(0xFF1E242D))),
            topLeft = bodyTL,
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(unit * 0.095f)
        )
        drawRoundRect(
            Color(0xFF0A0D12),
            topLeft = bodyTL + Offset(unit * 0.02f, unit * 0.02f),
            size = Size(bodyW - unit * 0.04f, bodyH - unit * 0.04f),
            cornerRadius = CornerRadius(unit * 0.075f)
        )

        val ringC = Offset(c.x, c.y - unit * 0.015f)
        val rings = listOf(
            Triple(unit * 0.115f, SolarOrange, 0.72f),
            Triple(unit * 0.083f, activeColor, 0.5f),
            Triple(unit * 0.051f, heartColor, 0.85f)
        )
        rings.forEach { (r, color, p) ->
            drawCircle(color.copy(alpha = 0.2f), radius = r, center = ringC, style = Stroke(unit * 0.017f))
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(ringC.x - r, ringC.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(unit * 0.017f, cap = StrokeCap.Round)
            )
        }
    }
}
