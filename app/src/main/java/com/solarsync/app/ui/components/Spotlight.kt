package com.solarsync.app.ui.components

import androidx.compose.foundation.Canvas
import com.solarsync.app.ui.theme.ensureContrast
import com.solarsync.app.ui.theme.AA_UI
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarsync.app.ui.theme.LocalSpotlight

/** Spotlight's card radius. */
val SpotRadius = 26.dp

/** Spotlight's type: built on the theme's Onest so every screen matches Today. */
object SpotType {
    val hero: TextStyle @Composable get() = MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp, lineHeight = 84.sp, letterSpacing = (-3).sp)
    val big: TextStyle @Composable get() = MaterialTheme.typography.displayLarge.copy(fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp)
    val value: TextStyle @Composable get() = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
    val label: TextStyle @Composable get() = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val strong: TextStyle @Composable get() = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val foot: TextStyle @Composable get() = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)
    /** Hero numbers that stand straight on the ground. */
    val display: TextStyle @Composable get() = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp, lineHeight = 100.sp, letterSpacing = (-4).sp)
    /** Editorial sentences. */
    val headline: TextStyle @Composable get() = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
}

/**
 * The accent-filled hero card that opens each screen, as Today's steps card: a label with an optional chip,
 * one huge number, a line of context and a [footer] (meter or bars). Text inside reads in the accent's own
 * on-colour; [LocalContentColor] carries it to the footer.
 */
@Composable
fun SpotHero(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    chip: String? = null,
    sub: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    footer: @Composable ColumnScope.() -> Unit = {}
) {
    val spot = LocalSpotlight.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.accent)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 20.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides spot.onAccent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = SpotType.strong, color = spot.onAccent, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (chip != null) {
                    Text(
                        chip,
                        style = SpotType.strong.copy(fontSize = 12.sp),
                        color = spot.accent,
                        maxLines = 1,
                        modifier = Modifier.clip(CircleShape).background(spot.onAccent).padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 10.dp)) {
                FitText(value, style = SpotType.hero, color = spot.onAccent, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
                if (unit != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(unit, style = SpotType.strong.copy(fontSize = 16.sp), color = spot.onAccentSoft, maxLines = 1, modifier = Modifier.alignByBaseline())
                }
            }
            if (sub != null) {
                Text(sub, style = SpotType.label, color = spot.onAccentSoft)
            }
            footer()
        }
    }
}

/** Today's 40-capsule goal meter, drawn on the hero. */
@Composable
fun HeroMeter(progress: Float, description: String, modifier: Modifier = Modifier) {
    val spot = LocalSpotlight.current
    CapsuleMeter(
        progress = progress,
        color = spot.onAccent,
        track = spot.accentDim,
        capsules = 40,
        description = description,
        modifier = modifier.padding(top = 20.dp).fillMaxWidth().height(28.dp)
    )
}

/** Figures in a row on the hero: a small label over each value. */
@Composable
fun HeroFigures(figures: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (figures.isEmpty()) return
    val spot = LocalSpotlight.current
    Row(modifier.fillMaxWidth().padding(top = 18.dp)) {
        figures.forEach { (title, v) ->
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = SpotType.foot, color = spot.onAccentSoft, maxLines = 1)
                FitText(v, style = SpotType.value.copy(fontSize = 20.sp, lineHeight = 26.sp), color = spot.onAccent)
            }
        }
    }
}

/**
 * Thin capsule bars, as Today's heart card: one per value, the [highlight]ed one at full strength.
 * Zero values draw as short stubs. Heights run from [floor] up to the largest value.
 */
@Composable
fun ThinBars(
    values: List<Float>,
    color: androidx.compose.ui.graphics.Color,
    description: String,
    modifier: Modifier = Modifier,
    dim: androidx.compose.ui.graphics.Color = color.copy(alpha = 0.45f),
    highlight: Int? = values.lastIndex,
    barWidth: androidx.compose.ui.unit.Dp = 3.4.dp,
    floor: Float = 0f
) {
    val stub = LocalSpotlight.current.tile
    Canvas(modifier.semantics { contentDescription = description }) {
        if (values.isEmpty()) return@Canvas
        val barW = barWidth.toPx().coerceAtMost(size.width / values.size)
        val gap = if (values.size > 1) (size.width - barW * values.size) / (values.size - 1) else 0f
        val radius = CornerRadius(barW / 2, barW / 2)
        val span = (values.max() - floor).takeIf { it > 0f } ?: 1f
        val minH = 4.dp.toPx()
        values.forEachIndexed { i, v ->
            val h = if (v <= 0f) minH else minH + (size.height - minH) * ((v - floor) / span).coerceIn(0f, 1f)
            val c = when {
                v <= 0f -> stub
                i == highlight -> color
                else -> dim
            }
            drawRoundRect(c, Offset(i * (barW + gap), size.height - h), Size(barW, h), radius)
        }
    }
}

/** A graphite card with a small label on top, as Today's sleep and active cards. */
@Composable
fun SpotCard(
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val spot = LocalSpotlight.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.card)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open ${label.lowercase()}", onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = SpotType.label, color = spot.muted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            trailing?.invoke()
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** A number with its unit set small on the same baseline. */
@Composable
fun SpotValue(value: String, unit: String? = null, modifier: Modifier = Modifier, style: TextStyle = SpotType.value) {
    val spot = LocalSpotlight.current
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        FitText(value, style = style, color = spot.text, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
        if (!unit.isNullOrEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(unit, style = SpotType.label, color = spot.muted, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
    }
}

/** Small figures as a row of graphite cards, e.g. Max / Min / Readings under a hero. */
@Composable
fun SpotStats(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    val spot = LocalSpotlight.current
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        stats.forEach { (title, v) ->
            SpotCard(title, Modifier.weight(1f).fillMaxHeight().heightIn(min = 86.dp)) {
                Spacer(Modifier.weight(1f))
                FitText(v, style = SpotType.value.copy(fontSize = 24.sp, lineHeight = 30.sp), color = spot.text)
            }
        }
    }
}

/** A bento tile for one metric: icon and label, a big value, and an optional mini chart along the bottom. */
@Composable
fun MetricTile(
    label: String,
    icon: ImageVector,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    container: Color = LocalSpotlight.current.card,
    tint: Color = LocalSpotlight.current.accentInk,
    onClick: (() -> Unit)? = null,
    sub: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val spot = LocalSpotlight.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SpotRadius))
            .background(container)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open ${label.lowercase()}", onClick = onClick) else Modifier)
            .padding(16.dp),
        // Spreads to a minimum height without ever claiming the parent's whole height.
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = ensureContrast(tint, listOf(container), AA_UI, spot.text), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, style = SpotType.label, color = spot.muted)
            }
            SpotValue(value, unit, Modifier.padding(top = 10.dp))
            if (sub != null) {
                Text(sub, style = SpotType.foot, color = spot.muted)
            }
        }
        Column(Modifier.padding(top = 12.dp), content = content)
    }
}

private const val GAUGE_SWEEP = 260f

/** An open arc with the gap at the bottom, drawn in once, with [content] in its middle. Give it a width. */
@Composable
fun Gauge(
    progress: Float,
    modifier: Modifier = Modifier,
    // As the tab bar: the accent on graphite, so a pale accent keeps its colour on white.
    color: Color = LocalSpotlight.current.navAccent,
    track: Color = LocalSpotlight.current.navBar,
    stroke: Dp = 22.dp,
    description: String? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val entered = rememberEntered()
    val target = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val shown = animateFloatAsState(if (entered) target else 0f, tween(ENTRY_MS, easing = FastOutSlowInEasing), label = "gauge")
    Box(
        modifier = modifier
            // The open bottom needs less height than a full circle.
            .aspectRatio(1.12f)
            .then(if (description != null) Modifier.semantics(mergeDescendants = true) { contentDescription = description } else Modifier)
            .drawBehind {
                val width = stroke.toPx()
                val topLeft = Offset(width / 2, width / 2)
                val arc = Size(size.width - width, size.width - width)
                val style = Stroke(width, cap = StrokeCap.Round)
                val start = 270f - GAUGE_SWEEP / 2
                drawArc(track, start, GAUGE_SWEEP, false, topLeft, arc, style = style)
                val value = shown.value // read while drawing: only the draw phase re-runs
                if (value > 0f) drawArc(color, start, GAUGE_SWEEP * value, false, topLeft, arc, style = Stroke(width * 0.64f, cap = StrokeCap.Round))
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}
