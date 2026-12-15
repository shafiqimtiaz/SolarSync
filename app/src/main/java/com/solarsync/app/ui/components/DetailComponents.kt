package com.solarsync.app.ui.components

import com.solarsync.app.ui.theme.LocalDarkTheme
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun HeadlineMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    secondary: List<Pair<String, String>> = emptyList(),
    extra: @Composable ColumnScope.() -> Unit = {}
) {
    SolarCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(icon, size = 40.dp, color = color)
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            FitText(
                text = value,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = unit,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        extra()
        if (secondary.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                secondary.forEach { (title, v) ->
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = v,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChartCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    SolarCard(modifier = modifier.fillMaxWidth()) {
        SectionTitle(title, trailing = trailing)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

/** Where a row sits in a card that is spread over several lazy-list items. */
private enum class CardSegment { Header, Middle, Last, Single }

/**
 * Shapes and outlines one slice of a card, so that a long list inside a card can still be a real LazyColumn
 * (only visible rows are composed). Slices butt against each other; the border is drawn per slice.
 */
/** Item spacing of the lazy lists that host card slices. */
private val LIST_SPACING = 16.dp

@Composable
private fun CardSlice(segment: CardSegment, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val radius = if (LocalDarkTheme.current) 26.dp else 24.dp
    val shape = when (segment) {
        CardSegment.Header -> RoundedCornerShape(topStart = radius, topEnd = radius)
        CardSegment.Middle -> RectangleShape
        CardSegment.Last -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        CardSegment.Single -> RoundedCornerShape(radius)
    }
    val surface = MaterialTheme.colorScheme.surfaceContainer
    // Borderless like Today's cards: the edge is drawn in the card's own colour.
    val borderColor = surface
    val closesCard = segment == CardSegment.Last || segment == CardSegment.Single
    Column(
        modifier = modifier
            // The host list spaces its items by LIST_SPACING; give that gap back so slices touch inside one card.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val gap = if (segment == CardSegment.Last || segment == CardSegment.Single) 0 else LIST_SPACING.roundToPx()
                layout(placeable.width, (placeable.height - gap).coerceAtLeast(0)) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .padding(end = PopShadow, bottom = if (closesCard) PopShadow else 0.dp)
            // Each slice casts its own copy of the hard shadow; the next slice's surface covers the overlap.
            .popShadow(shape, PopShadow, MaterialTheme.colorScheme.scrim)
            .background(surface, shape)
            .drawWithCache {
                val stroke = PopBorder.toPx()
                val half = stroke / 2f
                val r = radius.toPx()
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    when (segment) {
                        CardSegment.Header -> {
                            moveTo(half, h)
                            lineTo(half, r)
                            arcTo(Rect(half, half, half + 2 * (r - half), half + 2 * (r - half)), 180f, 90f, false)
                            lineTo(w - r, half)
                            arcTo(Rect(w - half - 2 * (r - half), half, w - half, half + 2 * (r - half)), 270f, 90f, false)
                            lineTo(w - half, h)
                        }
                        CardSegment.Middle -> {
                            moveTo(half, 0f); lineTo(half, h)
                            moveTo(w - half, 0f); lineTo(w - half, h)
                        }
                        CardSegment.Last -> {
                            moveTo(half, 0f)
                            lineTo(half, h - r)
                            arcTo(Rect(half, h - half - 2 * (r - half), half + 2 * (r - half), h - half), 180f, -90f, false)
                            lineTo(w - r, h - half)
                            arcTo(Rect(w - half - 2 * (r - half), h - half - 2 * (r - half), w - half, h - half), 90f, -90f, false)
                            lineTo(w - half, 0f)
                        }
                        CardSegment.Single -> addRoundRect(
                            RoundRect(half, half, w - half, h - half, CornerRadius(r - half))
                        )
                    }
                }
                val style = Stroke(stroke)
                onDrawBehind { drawPath(path, borderColor, style = style) }
            },
        content = content
    )
}

/**
 * A titled card whose rows are lazy-list items (stable [key]s, one content type for rows), so even a year of
 * days costs only what is on screen. Use inside a LazyColumn instead of a card holding a plain Column.
 * With [onToggle] the card is an accordion: the header opens and closes it, and [expanded] says which it is.
 */
fun <T> LazyListScope.listCardItems(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    trailing: String? = null,
    rowContentType: String = "row",
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    row: @Composable (T) -> Unit
) {
    if (items.isEmpty()) return
    item(key = "$title-header", contentType = "card-header") {
        if (onToggle == null) {
            CardSlice(CardSegment.Header) {
                Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) {
                    SectionTitle(title, trailing = trailing)
                }
            }
        } else {
            val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
            CardSlice(if (expanded) CardSegment.Header else CardSegment.Single) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onToggle)
                        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                        .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = if (expanded) 8.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    Text(
                        trailing ?: "${items.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp).rotate(turn)
                    )
                }
            }
        }
    }
    if (!expanded) return
    itemsIndexed(items, key = { _, item -> key(item) }, contentType = { _, _ -> rowContentType }) { index, item ->
        val last = index == items.lastIndex
        CardSlice(if (last) CardSegment.Last else CardSegment.Middle) {
            if (index > 0) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Box(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (last) 32.dp else 12.dp)) { row(item) }
        }
    }
}

@Composable
fun ValueRow(
    primary: String,
    value: String,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = valueColor)
    }
}
