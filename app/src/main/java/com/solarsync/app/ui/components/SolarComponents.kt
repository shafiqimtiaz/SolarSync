package com.solarsync.app.ui.components

import androidx.compose.ui.semantics.contentDescription
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.solarsync.app.ui.theme.AA_UI
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.bannerFill
import com.solarsync.app.ui.theme.bestOn
import com.solarsync.app.ui.theme.ensureContrast
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ScreenGutter = 18.dp

/** How far a card's hard shadow sits below and to the right of it. Zero: cards are flat, edged by a hairline. */
val PopShadow = 0.dp
val PopBorder = 1.dp

/** A solid, offset copy of [shape] behind the element: the flat "sticker" shadow used across the app. */
fun Modifier.popShadow(shape: Shape, offset: Dp, color: Color): Modifier = drawBehind {
    if (offset <= 0.dp) return@drawBehind
    val o = offset.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    translate(o, o) { drawOutline(outline, color) }
}

@Composable
fun SolarCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    // Spotlight's flat, borderless graphite slab. Pressing it sinks it slightly on the expressive spatial spring.
    val shape = RoundedCornerShape(SpotRadius)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "press"
    )
    val placed = modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
    if (onClick != null) {
        Surface(
            onClick = onClick, modifier = placed, shape = shape, color = containerColor,
            interactionSource = interaction, content = body
        )
    } else {
        Surface(modifier = placed, shape = shape, color = containerColor, content = body)
    }
}

@Composable
fun IconChip(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    color: Color = MaterialTheme.colorScheme.primary
) {
    // Spotlight's icon tile, as on Today's workout card: a rounded graphite square with the glyph in the
    // metric's colour, deepened or lightened as needed to keep 3:1 against the tile.
    val spot = LocalSpotlight.current
    Box(
        modifier = modifier
            .size(size)
            .background(spot.tile, RoundedCornerShape(size * 0.32f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = ensureContrast(color, listOf(spot.tile), AA_UI, spot.text), modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    secondSubtitle: String? = null,
    sparkline: List<Float> = emptyList(),
    onClick: (() -> Unit)? = null,
    glyph: @Composable (() -> Unit)? = null
) {
    // Spotlight's small card, as Today's: label on top, a bold figure, grey notes, an optional sparkline.
    SpotCard(label = label, modifier = modifier, onClick = onClick, trailing = glyph) {
        SpotValue(value, unit, Modifier.semantics { contentDescription = "$label, $value $unit" })
        if (subtitle != null) {
            Text(text = subtitle, style = SpotType.foot, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (secondSubtitle != null) {
            Text(text = secondSubtitle, style = SpotType.foot, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.weight(1f, fill = true).defaultMinSize(minHeight = 10.dp))
        if (sparkline.size >= 2) {
            Sparkline(
                data = sparkline,
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            )
        }
    }
}

@Composable
fun BatteryGlyph(percent: Int?, color: Color, modifier: Modifier = Modifier) {
    val outline = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    Canvas(modifier = modifier.size(width = 26.dp, height = 14.dp)) {
        val nub = 2.5.dp.toPx()
        val bodyW = size.width - nub
        val stroke = 1.5.dp.toPx()
        val radius = CornerRadius(3.5.dp.toPx())
        drawRoundRect(
            outline,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(bodyW - stroke, size.height - stroke),
            cornerRadius = radius,
            style = Stroke(stroke)
        )
        drawRoundRect(
            outline,
            topLeft = Offset(bodyW + 0.5.dp.toPx(), size.height * 0.3f),
            size = Size(nub - 0.5.dp.toPx(), size.height * 0.4f),
            cornerRadius = CornerRadius(1.dp.toPx())
        )
        val fraction = ((percent ?: 0) / 100f).coerceIn(0f, 1f)
        val pad = stroke + 1.5.dp.toPx()
        if (fraction > 0f) {
            drawRoundRect(
                color,
                topLeft = Offset(pad, pad),
                size = Size((bodyW - 2 * pad) * fraction, size.height - 2 * pad),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    // Spotlight's header, as on Today: a round graphite button (back), a small grey line over the title,
    // and any actions on the right.
    val spot = LocalSpotlight.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = ScreenGutter)
            .padding(top = 12.dp, bottom = 10.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(spot.tile)
                    .clickable(role = Role.Button, onClickLabel = "Go back", onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = spot.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            if (subtitle != null) {
                Text(subtitle, style = SpotType.label.copy(fontSize = 12.sp), color = spot.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = title,
                // Tab roots get the large title.
                style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                color = spot.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
        }
        CompositionLocalProvider(LocalContentColor provides spot.text) {
            actions()
        }
    }
}

/** An empty state straight on the ground: what is missing, one short line on what to do, and maybe the button for it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyStateCard(
    icon: ImageVector,
    color: Color,
    title: String,
    message: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val spot = LocalSpotlight.current
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(96.dp).background(spot.card, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = ensureContrast(color, listOf(spot.card), AA_UI, spot.text), modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = SpotType.headline.copy(fontSize = 22.sp, lineHeight = 28.sp), color = spot.text, textAlign = TextAlign.Center)
        if (message != null) {
            Spacer(Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = spot.muted, textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction, shapes = ButtonDefaults.shapes()) { Text(actionLabel) }
        }
    }
}

@Composable
fun StatusBanner(
    text: String,
    tone: Color,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** Adds a close button after the action. */
    onDismiss: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LocalSpotlight.current.bannerFill(tone)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onAction,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tone, contentColor = bestOn(tone)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) { Text(actionLabel, style = MaterialTheme.typography.labelLarge) }
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * A single-line number that shrinks (10% at a time, down to 14 sp) until it fits the width it is given,
 * so large values and large system font sizes never clip.
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) {
    var fitted by remember(text, style) { mutableStateOf(style) }
    Text(
        text = text,
        style = fitted,
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
        onTextLayout = { result ->
            val size = fitted.fontSize
            if (result.didOverflowWidth && size.isSp && size.value > MIN_FIT_SP) {
                fitted = fitted.copy(fontSize = (size.value * 0.9f).coerceAtLeast(MIN_FIT_SP).sp)
            }
        }
    )
}

private const val MIN_FIT_SP = 14f

/**
 * Today's goal meter: a row of thin capsules, the first [progress] share filled in [color]. Filling animates on the
 * expressive spatial spring.
 */
@Composable
fun CapsuleMeter(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    track: Color = color.copy(alpha = 0.22f),
    capsules: Int = 32,
    description: String? = null
) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), MaterialTheme.motionScheme.slowSpatialSpec(), label = "meter")
    val filled = if (progress > 0f) (shown * capsules).roundToInt().coerceIn(1, capsules) else 0
    Row(
        modifier = modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(capsules) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (i < filled) color else track)
            )
        }
    }
}
