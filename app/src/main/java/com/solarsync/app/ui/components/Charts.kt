package com.solarsync.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

private const val MAX_LINE_POINTS = 120

private fun downsample(data: List<Float>, target: Int): List<Float> {
    if (data.size <= target) return data
    val bucket = data.size.toFloat() / target
    return List(target) { i ->
        val from = (i * bucket).toInt()
        val to = max(from + 1, ((i + 1) * bucket).toInt()).coerceAtMost(data.size)
        data.subList(from, to).average().toFloat()
    }
}

private fun smoothPath(points: List<Offset>): Path {
    val path = Path()
    points.forEachIndexed { i, p ->
        if (i == 0) {
            path.moveTo(p.x, p.y)
        } else {
            val prev = points[i - 1]
            val midX = (prev.x + p.x) / 2f
            path.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
        }
    }
    return path
}

private fun niceBounds(min: Float, max: Float, minSpan: Float): Pair<Float, Float> {
    var lo = floor(min)
    var hi = ceil(max)
    if (hi - lo < minSpan) {
        val extra = (minSpan - (hi - lo)) / 2f
        lo = floor(lo - extra)
        hi = ceil(hi + extra)
    }
    return lo to hi
}

private fun DrawScope.drawAxisLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    rightEdge: Float,
    centerY: Float
): TextLayoutResult {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(rightEdge - layout.size.width, centerY - layout.size.height / 2f))
    return layout
}

@Composable
fun LineAreaChart(
    data: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    minSpan: Float = 10f,
    xLabels: List<String> = emptyList()
) {
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val measurer = rememberTextMeasurer()
    val points = downsample(data, MAX_LINE_POINTS)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
            if (points.size < 2) return@Canvas
            val (lo, hi) = niceBounds(points.min(), points.max(), minSpan)
            val levels = listOf(hi, (hi + lo) / 2f, lo)
            val labelWidth = levels.maxOf { measurer.measure(it.toInt().toString(), axisStyle).size.width }
            val xLabelHeight = if (xLabels.isEmpty()) 0 else measurer.measure("00", axisStyle).size.height
            val gap = 20.dp.toPx()
            val plotRight = size.width - labelWidth - gap
            val inset = 8.dp.toPx()
            val top = inset
            val bottom = size.height - inset - if (xLabels.isEmpty()) 0f else xLabelHeight + 8.dp.toPx()

            fun yOf(v: Float) = bottom - (v - lo) / (hi - lo) * (bottom - top)

            levels.forEach { level ->
                val y = yOf(level)
                drawLine(gridColor, Offset(0f, y), Offset(plotRight, y), strokeWidth = 1.dp.toPx())
                drawAxisLabel(measurer, level.toInt().toString(), axisStyle, size.width, y)
            }

            val stepX = plotRight / (points.size - 1)
            val offsets = points.mapIndexed { i, v -> Offset(i * stepX, yOf(v)) }
            val line = smoothPath(offsets)

            val area = Path().apply {
                addPath(line)
                lineTo(offsets.last().x, bottom)
                lineTo(offsets.first().x, bottom)
                close()
            }
            drawPath(
                area,
                Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.38f), color.copy(alpha = 0f)),
                    startY = top,
                    endY = bottom
                )
            )
            drawPath(
                line,
                color,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val end = offsets.last()
            drawCircle(color.copy(alpha = 0.25f), radius = 10.dp.toPx(), center = end)
            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = end)
            drawCircle(color, radius = 3.5.dp.toPx(), center = end)

            xLabels.forEachIndexed { i, text ->
                val layout = measurer.measure(text, axisStyle)
                val anchor = if (xLabels.size == 1) 0f else plotRight * i / (xLabels.size - 1)
                val x = when (i) {
                    0 -> 0f
                    xLabels.lastIndex -> plotRight - layout.size.width
                    else -> anchor - layout.size.width / 2f
                }
                drawText(layout, topLeft = Offset(x, bottom + inset + 4.dp.toPx()))
            }
    }
}

@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    labelEvery: Int = 1,
    goal: Float? = null,
    /** Optional second series drawn as a line over the bars (null = no value that day). */
    lineValues: List<Float?> = emptyList(),
    lineColor: Color = Color.White
) {
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val goalColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val measurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (values.isEmpty()) return@Canvas
        val dataMax = max(max(values.max(), goal ?: 0f), lineValues.filterNotNull().maxOrNull() ?: 0f)
        val hi = niceCeil(dataMax)
        val levels = listOf(hi, hi / 2f, 0f)
        val labelTexts = levels.map { formatAxis(it) }
        val labelWidth = labelTexts.maxOf { measurer.measure(it, axisStyle).size.width }
        val xLabelHeight = measurer.measure("00", axisStyle).size.height
        val gap = 10.dp.toPx()
        val plotRight = size.width - labelWidth - gap
        val top = 6.dp.toPx()
        val bottom = size.height - xLabelHeight - 8.dp.toPx()

        fun yOf(v: Float) = bottom - v / hi * (bottom - top)

        levels.forEachIndexed { i, level ->
            val y = yOf(level)
            drawLine(gridColor, Offset(0f, y), Offset(plotRight, y), strokeWidth = 1.dp.toPx())
            drawAxisLabel(measurer, labelTexts[i], axisStyle, size.width, y)
        }

        if (goal != null) {
            val y = yOf(goal)
            drawLine(
                goalColor,
                Offset(0f, y),
                Offset(plotRight, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )
        }

        val slot = plotRight / values.size
        val barWidth = (slot * 0.62f).coerceAtMost(26.dp.toPx())
        val radius = (barWidth / 2f).coerceAtMost(8.dp.toPx())
        val peak = values.max()
        values.forEachIndexed { i, v ->
            val cx = slot * i + slot / 2f
            if (labels.getOrNull(i) != null && i % labelEvery == 0) {
                val layout = measurer.measure(labels[i], axisStyle)
                drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, bottom + 8.dp.toPx()))
            }
            if (v <= 0f) return@forEachIndexed
            val barTop = yOf(v).coerceAtMost(bottom - 3.dp.toPx())
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = cx - barWidth / 2f,
                        top = barTop,
                        right = cx + barWidth / 2f,
                        bottom = bottom,
                        topLeftCornerRadius = CornerRadius(radius),
                        topRightCornerRadius = CornerRadius(radius),
                        bottomLeftCornerRadius = CornerRadius(0f),
                        bottomRightCornerRadius = CornerRadius(0f)
                    )
                )
            }
            val emphasis = if (v == peak) 1f else 0.78f
            drawPath(
                path,
                Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = emphasis), color.copy(alpha = 0.35f * emphasis)),
                    startY = barTop,
                    endY = bottom
                )
            )
        }

        if (lineValues.any { it != null }) {
            val points = lineValues.mapIndexedNotNull { i, v -> v?.let { Offset(slot * i + slot / 2f, yOf(it)) } }
            val path = Path()
            var penDown = false
            lineValues.forEachIndexed { i, v ->
                if (v == null) {
                    penDown = false
                } else {
                    val p = Offset(slot * i + slot / 2f, yOf(v))
                    if (penDown) path.lineTo(p.x, p.y) else path.moveTo(p.x, p.y)
                    penDown = true
                }
            }
            drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val dot = if (points.size > 14) 2.dp.toPx() else 3.5.dp.toPx()
            points.forEach { drawCircle(lineColor, radius = dot, center = it) }
        }
    }
}

private fun niceCeil(v: Float): Float {
    if (v <= 4f) return 4f
    val magnitude = Math.pow(10.0, floor(Math.log10(v.toDouble()))).toFloat()
    val steps = listOf(1f, 1.2f, 1.5f, 2f, 2.5f, 3f, 4f, 5f, 6f, 8f, 10f)
    return steps.map { it * magnitude }.first { it >= v }
}

private fun formatAxis(v: Float): String = when {
    v >= 10_000f -> "${(v / 1000f).toInt()}k"
    v >= 1_000f -> String.format("%.1fk", v / 1000f).replace(".0k", "k")
    else -> v.toInt().toString()
}

@Composable
fun Sparkline(
    data: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val points = downsample(data, 40)
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val lo = points.min()
        val hi = points.max()
        val span = if (hi - lo < 0.001f) 1f else hi - lo
        val pad = 3.dp.toPx()
        val stepX = (size.width - 2 * pad) / (points.size - 1)
        val offsets = points.mapIndexed { i, v ->
            Offset(pad + i * stepX, size.height - pad - (v - lo) / span * (size.height - 2 * pad))
        }
        val line = smoothPath(offsets)
        val area = Path().apply {
            addPath(line)
            lineTo(offsets.last().x, size.height)
            lineTo(offsets.first().x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f))))
        drawPath(line, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 3.dp.toPx(), center = offsets.last())
    }
}
