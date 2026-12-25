package com.solarsync.app.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.solarsync.app.domain.MAX_CHART_POINTS
import com.solarsync.app.ui.theme.dimmedBar
import com.solarsync.app.domain.barChartDescription
import com.solarsync.app.domain.downsample
import com.solarsync.app.domain.lineChartDescription
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Charts are drawn with drawWithCache: paths, brushes, strokes and measured text are built once per
// (data, size) and the draw lambda only replays them. Nothing is allocated per frame.

/** Chart text keeps up with the system font size, but not beyond 1.3x or the axis labels would crowd the plot. */
private const val MAX_CHART_FONT_SCALE = 1.3f

@Composable
private fun rememberChartDensity(): Density {
    val density = LocalDensity.current
    return remember(density) { Density(density.density, min(density.fontScale, MAX_CHART_FONT_SCALE)) }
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
    if (hi - lo < 1f) hi = lo + 1f // flat data: never divide by zero
    return lo to hi
}

private fun finite(v: Float): Float = if (v.isFinite()) v else 0f

private fun DrawScope.drawAxisLabel(layout: TextLayoutResult, rightEdge: Float, centerY: Float) {
    drawText(layout, topLeft = Offset(rightEdge - layout.size.width, centerY - layout.size.height / 2f))
}

@Composable
fun LineAreaChart(
    data: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    minSpan: Float = 10f,
    xLabels: List<String> = emptyList(),
    /** What a screen reader says; defaults to the range and average of [data]. */
    description: String? = null,
    /** Shaded value ranges behind the line (from, to, colour), e.g. heart-rate zones. Clipped to the plot. */
    bands: List<Triple<Float, Float, Color>> = emptyList(),
    /** Indices into [data] to circle, e.g. readings that look like sensor glitches. */
    markers: List<Int> = emptyList(),
    /** When set, tapping or dragging on the chart picks a point and this text for it shows above the chart. */
    pointLabel: ((Int) -> String)? = null
) {
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val markerColor = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val chartDensity = rememberChartDensity()
    // Missing values are dropped, not drawn as zero; the line's spacing closes up over them.
    val points = remember(data) { downsample(data.filter { it.isFinite() }, MAX_CHART_POINTS) }
    val summary = description ?: remember(data) { lineChartDescription("Chart", data, "") }
    var selected by remember(data) { mutableStateOf<Int?>(null) }
    // The line draws in from the left the first time the chart shows.
    val entered = rememberEntered()
    val reveal by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "reveal"
    )
    // Width of the plot area, written while drawing and read by the touch handler.
    val plotWidth = remember { floatArrayOf(0f) }
    val pick: (Float) -> Unit = { x ->
        val w = plotWidth[0]
        if (w > 0f && data.size > 1) selected = ((x / w).coerceIn(0f, 1f) * (data.size - 1)).roundToInt()
    }

    Column(modifier = modifier.fillMaxWidth()) {
    if (pointLabel != null) {
        Text(
            // Blank until a point is picked, so picking one does not move the chart.
            text = selected?.let { pointLabel(it) } ?: " ",
            style = MaterialTheme.typography.labelLarge,
            color = color,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = summary }
            .then(
                if (pointLabel != null) {
                    Modifier
                        .pointerInput(data) { detectTapGestures { pick(it.x) } }
                        .pointerInput(data) { detectHorizontalDragGestures { change, _ -> pick(change.position.x) } }
                } else {
                    Modifier
                }
            )
            .drawWithCache {
                if (points.size < 2) return@drawWithCache onDrawBehind {}
                val (lo, hi) = niceBounds(points.min(), points.max(), minSpan)
                val levels = listOf(hi, lo)
                val levelLayouts = levels.map { measurer.measure(it.toInt().toString(), axisStyle, density = chartDensity) }
                val labelWidth = levelLayouts.maxOf { it.size.width }
                val xLabelLayouts = xLabels.map { measurer.measure(it, axisStyle, density = chartDensity) }
                val xLabelHeight = xLabelLayouts.maxOfOrNull { it.size.height } ?: 0
                val gap = 12.dp.toPx()
                val plotRight = size.width - labelWidth - gap
                val inset = 8.dp.toPx()
                val top = inset
                val bottom = size.height - inset - if (xLabels.isEmpty()) 0f else xLabelHeight + 8.dp.toPx()

                fun yOf(v: Float) = bottom - (v - lo) / (hi - lo) * (bottom - top)

                val levelYs = levels.map(::yOf)
                plotWidth[0] = plotRight
                fun xOfIndex(i: Int) = if (data.size > 1) plotRight * i / (data.size - 1) else 0f
                val bandRects = bands.mapNotNull { (from, to, c) ->
                    val a = from.coerceIn(lo, hi)
                    val b = to.coerceIn(lo, hi)
                    if (b <= a) null else Triple(yOf(b), yOf(a), c)
                }
                val markerPoints = markers.filter { it in data.indices && data[it].isFinite() }.map { Offset(xOfIndex(it), yOf(data[it])) }
                val stepX = plotRight / (points.size - 1)
                val offsets = points.mapIndexed { i, v -> Offset(i * stepX, yOf(v)) }
                val line = smoothPath(offsets)
                val area = Path().apply {
                    addPath(line)
                    lineTo(offsets.last().x, bottom)
                    lineTo(offsets.first().x, bottom)
                    close()
                }
                val areaBrush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.38f), color.copy(alpha = 0f)),
                    startY = top,
                    endY = bottom
                )
                val lineStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val gridStroke = 1.dp.toPx()
                val end = offsets.last()
                val haloColor = color.copy(alpha = 0.25f)
                val xLabelPositions = xLabelLayouts.mapIndexed { i, layout ->
                    val anchor = if (xLabelLayouts.size == 1) 0f else plotRight * i / (xLabelLayouts.size - 1)
                    val x = when (i) {
                        0 -> 0f
                        xLabelLayouts.lastIndex -> plotRight - layout.size.width
                        else -> anchor - layout.size.width / 2f
                    }
                    Offset(x, bottom + inset + 4.dp.toPx())
                }
                val haloRadius = 10.dp.toPx()
                val whiteRadius = 5.5.dp.toPx()
                val dotRadius = 3.5.dp.toPx()

                val markerStroke = Stroke(width = 1.5.dp.toPx())

                onDrawBehind {
                    bandRects.forEach { (yTop, yBottom, c) ->
                        drawRect(c.copy(alpha = 0.10f), topLeft = Offset(0f, yTop), size = androidx.compose.ui.geometry.Size(plotRight, yBottom - yTop))
                    }
                    levelYs.forEachIndexed { i, y ->
                        drawLine(gridColor, Offset(0f, y), Offset(plotRight, y), strokeWidth = gridStroke)
                        drawAxisLabel(levelLayouts[i], size.width, y)
                    }
                    clipRect(right = plotRight * reveal + lineStroke.width) {
                        drawPath(area, areaBrush)
                        drawPath(line, color, style = lineStroke)
                        markerPoints.forEach { drawCircle(markerColor, radius = whiteRadius, center = it, style = markerStroke) }
                    }
                    if (reveal >= 1f) {
                        drawCircle(haloColor, radius = haloRadius, center = end)
                        drawCircle(markerColor, radius = whiteRadius, center = end)
                        drawCircle(color, radius = dotRadius, center = end)
                    }
                    selected?.takeIf { it in data.indices && data[it].isFinite() }?.let { i ->
                        val p = Offset(xOfIndex(i), yOf(data[i]))
                        drawLine(markerColor.copy(alpha = 0.4f), Offset(p.x, top), Offset(p.x, bottom), strokeWidth = gridStroke)
                        drawCircle(markerColor, radius = whiteRadius, center = p)
                        drawCircle(color, radius = dotRadius, center = p)
                    }
                    xLabelLayouts.forEachIndexed { i, layout -> drawText(layout, topLeft = xLabelPositions[i]) }
                }
            }
    )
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
    lineColor: Color = MaterialTheme.colorScheme.onSurface,
    /** What a screen reader says; defaults to a summary of [values]. */
    description: String? = null
) {
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dimColor = dimmedBar(color, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface)
    val stubColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val measurer = rememberTextMeasurer()
    val chartDensity = rememberChartDensity()
    val safeValues = remember(values) { values.map { finite(it).coerceAtLeast(0f) } }
    val summary = description ?: remember(values, goal) { barChartDescription("Chart", safeValues, "", goal) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = summary }
            .drawWithCache {
                if (safeValues.isEmpty()) return@drawWithCache onDrawBehind {}
                val dataMax = max(max(safeValues.max(), goal ?: 0f), lineValues.filterNotNull().maxOrNull() ?: 0f)
                val hi = niceCeil(dataMax)
                val levels = listOf(hi, hi / 2f, 0f)
                val levelLayouts = levels.map { measurer.measure(formatAxis(it), axisStyle, density = chartDensity) }
                val labelWidth = levelLayouts.maxOf { it.size.width }
                val xLabelHeight = measurer.measure("00", axisStyle, density = chartDensity).size.height
                val gap = 10.dp.toPx()
                val plotRight = size.width - labelWidth - gap
                val top = 6.dp.toPx()
                val bottom = size.height - xLabelHeight - 8.dp.toPx()

                fun yOf(v: Float) = bottom - v / hi * (bottom - top)

                val levelYs = levels.map(::yOf)
                val goalY = goal?.let(::yOf)
                val slot = plotRight / safeValues.size
                // Thin capsules, as on Today.
                val barWidth = (slot * 0.5f).coerceAtMost(14.dp.toPx())
                val radius = barWidth / 2f
                val peak = safeValues.max()
                val minBarHeight = 3.dp.toPx()

                class Bar(val path: Path, val brush: Brush)

                val bars = safeValues.mapIndexed { i, v ->
                    val cx = slot * i + slot / 2f
                    if (v <= 0f) {
                        // An empty slot is a short stub, so the run of days stays readable.
                        val stub = Path().apply {
                            addRoundRect(RoundRect(cx - barWidth / 2f, bottom - minBarHeight, cx + barWidth / 2f, bottom, CornerRadius(radius)))
                        }
                        return@mapIndexed Bar(stub, SolidColor(stubColor))
                    }
                    val barTop = yOf(v).coerceAtMost(bottom - minBarHeight)
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = cx - barWidth / 2f, top = barTop, right = cx + barWidth / 2f, bottom = bottom,
                                topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                                bottomLeftCornerRadius = CornerRadius(radius), bottomRightCornerRadius = CornerRadius(radius)
                            )
                        )
                    }
                    // The peak bar at full strength, the rest dimmed, like Today's heart bars.
                    Bar(path, SolidColor(if (v == peak) color else dimColor))
                }
                val step = labelEvery.coerceAtLeast(1)
                val labelDraws = safeValues.indices.mapNotNull { i ->
                    val text = labels.getOrNull(i)
                    if (text == null || i % step != 0) {
                        null
                    } else {
                        val layout = measurer.measure(text, axisStyle, density = chartDensity)
                        layout to Offset(slot * i + slot / 2f - layout.size.width / 2f, bottom + 8.dp.toPx())
                    }
                }

                val hasLine = lineValues.any { it != null }
                val linePath = Path()
                val linePoints = ArrayList<Offset>()
                if (hasLine) {
                    var penDown = false
                    lineValues.forEachIndexed { i, v ->
                        if (v == null || i >= safeValues.size) {
                            penDown = false
                        } else {
                            val p = Offset(slot * i + slot / 2f, yOf(finite(v)))
                            if (penDown) linePath.lineTo(p.x, p.y) else linePath.moveTo(p.x, p.y)
                            linePoints.add(p)
                            penDown = true
                        }
                    }
                }
                val lineStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val dotRadius = if (linePoints.size > 14) 2.dp.toPx() else 3.5.dp.toPx()
                val gridStroke = 1.dp.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                val goalStroke = 1.5.dp.toPx()

                onDrawBehind {
                    levelYs.forEachIndexed { i, y ->
                        drawLine(gridColor, Offset(0f, y), Offset(plotRight, y), strokeWidth = gridStroke)
                        drawAxisLabel(levelLayouts[i], size.width, y)
                    }
                    if (goalY != null) {
                        drawLine(goalColor, Offset(0f, goalY), Offset(plotRight, goalY), strokeWidth = goalStroke, pathEffect = dash)
                    }
                    labelDraws.forEach { (layout, at) -> drawText(layout, topLeft = at) }
                    bars.forEach { bar -> if (bar != null) drawPath(bar.path, bar.brush) }
                    if (hasLine) {
                        drawPath(linePath, lineColor, style = lineStroke)
                        linePoints.forEach { drawCircle(lineColor, radius = dotRadius, center = it) }
                    }
                }
            }
    )
}

/** One day of a [RangeChart]: lowest, highest and average. */
class DayRange(val low: Float, val high: Float, val average: Float)

/** One capsule per day from its lowest to its highest value, the average punched out as a dot, and [line] across. */
@Composable
fun RangeChart(
    days: List<DayRange?>,
    line: List<Float?>,
    labels: List<String>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
    labelEvery: Int = 1
) {
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val lineColor = MaterialTheme.colorScheme.onSurface
    val ground = MaterialTheme.colorScheme.background
    val measurer = rememberTextMeasurer()
    val chartDensity = rememberChartDensity()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .drawWithCache {
                val all = days.filterNotNull().flatMap { listOf(it.low, it.high) } + line.filterNotNull()
                if (all.isEmpty()) return@drawWithCache onDrawBehind {}
                val lo = floor(all.min() / 10f) * 10f
                val hi = max(ceil(all.max() / 10f) * 10f, lo + 20f)
                val levels = listOf(hi, lo)
                val levelLayouts = levels.map { measurer.measure(it.toInt().toString(), axisStyle, density = chartDensity) }
                val plotRight = size.width - levelLayouts.maxOf { it.size.width } - 12.dp.toPx()
                val labelLayouts = labels.map { measurer.measure(it, axisStyle, density = chartDensity) }
                val top = 8.dp.toPx()
                val bottom = size.height - (labelLayouts.maxOfOrNull { it.size.height } ?: 0) - 14.dp.toPx()
                val slot = plotRight / days.size
                val width = (slot * 0.56f).coerceAtMost(10.dp.toPx())

                fun yOf(v: Float) = bottom - (v - lo) / (hi - lo) * (bottom - top)
                fun xOf(i: Int) = slot * i + slot / 2f

                val path = Path()
                var penDown = false
                line.forEachIndexed { i, v ->
                    if (v != null) {
                        if (penDown) path.lineTo(xOf(i), yOf(v)) else path.moveTo(xOf(i), yOf(v))
                    }
                    penDown = v != null
                }
                val lineStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

                onDrawBehind {
                    levels.forEachIndexed { i, v ->
                        drawLine(gridColor, Offset(0f, yOf(v)), Offset(plotRight, yOf(v)), strokeWidth = 1.dp.toPx())
                        drawAxisLabel(levelLayouts[i], size.width, yOf(v))
                    }
                    days.forEachIndexed { i, day ->
                        if (day == null) return@forEachIndexed
                        // A day with one value still draws as a whole round capsule.
                        val middle = (yOf(day.high) + yOf(day.low)) / 2f
                        val tall = max(yOf(day.low) - yOf(day.high), width)
                        drawRoundRect(
                            color, Offset(xOf(i) - width / 2f, middle - tall / 2f),
                            androidx.compose.ui.geometry.Size(width, tall), CornerRadius(width / 2f)
                        )
                        drawCircle(ground, radius = width * 0.34f, center = Offset(xOf(i), yOf(day.average)))
                    }
                    drawPath(path, lineColor, style = lineStroke)
                    labelLayouts.forEachIndexed { i, layout ->
                        if (i % labelEvery == 0) {
                            drawText(layout, topLeft = Offset((xOf(i) - layout.size.width / 2f).coerceAtLeast(0f), bottom + 14.dp.toPx()))
                        }
                    }
                }
            }
    )
}

/**
 * Large columns for a hero card: the [highlight]ed one in [color], the rest in [dim], zeroes as stubs,
 * labels underneath and an optional dashed [goal] line. No y axis: the hero's number is the reading.
 */
@Composable
fun ColumnBars(
    values: List<Float>,
    labels: List<String>,
    color: Color,
    dim: Color,
    stub: Color,
    labelColor: Color,
    highlight: Int?,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    labelEvery: Int = 1,
    goal: Float? = null
) {
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)
    val measurer = rememberTextMeasurer()
    val chartDensity = rememberChartDensity()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .drawWithCache {
                if (values.isEmpty()) return@drawWithCache onDrawBehind {}
                val hi = max(values.max(), goal ?: 0f).coerceAtLeast(1f)
                val labelLayouts = labels.map { measurer.measure(it, labelStyle, density = chartDensity) }
                val bottom = size.height - (labelLayouts.maxOfOrNull { it.size.height } ?: 0) - 8.dp.toPx()
                val slot = size.width / values.size
                val width = (slot * 0.64f).coerceAtMost(28.dp.toPx())
                val radius = CornerRadius(min(width / 2f, 8.dp.toPx()))
                val goalY = goal?.let { (bottom - it / hi * bottom).coerceAtLeast(1.dp.toPx()) }
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))

                onDrawBehind {
                    values.forEachIndexed { i, v ->
                        val tall = if (v <= 0f) 4.dp.toPx() else max(v / hi * bottom, min(width, 8.dp.toPx()))
                        val barColor = when {
                            v <= 0f -> stub
                            i == highlight -> color
                            else -> dim
                        }
                        drawRoundRect(
                            barColor, Offset(slot * i + (slot - width) / 2f, bottom - tall),
                            androidx.compose.ui.geometry.Size(width, tall), radius
                        )
                    }
                    if (goalY != null) {
                        drawLine(color, Offset(0f, goalY), Offset(size.width, goalY), strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
                    }
                    labelLayouts.forEachIndexed { i, layout ->
                        if (i % labelEvery == 0) {
                            val x = slot * i + slot / 2f - layout.size.width / 2f
                            drawText(layout, topLeft = Offset(x.coerceIn(0f, size.width - layout.size.width), bottom + 8.dp.toPx()))
                        }
                    }
                }
            }
    )
}

private fun niceCeil(v: Float): Float {
    if (!v.isFinite() || v <= 4f) return 4f
    val magnitude = 10.0.pow(floor(log10(v.toDouble()))).toFloat()
    val steps = listOf(1f, 1.2f, 1.5f, 2f, 2.5f, 3f, 4f, 5f, 6f, 8f, 10f)
    return steps.map { it * magnitude }.first { it >= v }
}

private fun formatAxis(v: Float): String = when {
    v >= 10_000f -> "${(v / 1000f).toInt()}k"
    v >= 1_000f -> String.format(Locale.US, "%.1fk", v / 1000f).replace(".0k", "k")
    else -> v.toInt().toString()
}

@Composable
fun Sparkline(
    data: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val points = remember(data) { downsample(data.filter { it.isFinite() }, 40) }
    Box(
        modifier = modifier.drawWithCache {
            if (points.size < 2) return@drawWithCache onDrawBehind {}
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
            val areaBrush = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f)))
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val dotRadius = 3.dp.toPx()
            val end = offsets.last()
            onDrawBehind {
                drawPath(area, areaBrush)
                drawPath(line, color, style = stroke)
                drawCircle(color, radius = dotRadius, center = end)
            }
        }
    )
}
