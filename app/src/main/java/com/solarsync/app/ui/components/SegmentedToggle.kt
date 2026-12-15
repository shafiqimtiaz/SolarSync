package com.solarsync.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.unit.IntOffset
import com.solarsync.app.ui.theme.LocalDarkTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.Ink


/**
 * Single-choice toggle, e.g. Day / Week / Month, as on Today: a pill track whose thumb slides to the chosen
 * option on the expressive spatial spring. Daylight's thumb is a white card; Spotlight's is filled in [accent].
 */
@Composable
fun <T> SegmentedToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val dark = LocalDarkTheme.current
    val thumb = if (dark) accent else MaterialTheme.colorScheme.surfaceContainer
    val onThumb = if (dark) contentColorOn(accent) else MaterialTheme.colorScheme.onSurface
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val position by animateFloatAsState(index.toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "thumb")
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(if (dark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp)
    ) {
        val segment = maxWidth / options.size
        Box(
            Modifier
                .matchParentSize()
                .wrapContentWidth(Alignment.Start)
                .offset { IntOffset((segment * position).roundToPx(), 0) }
                .width(segment)
                .clip(CircleShape)
                .background(thumb)
        )
        Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { i, (value, label) ->
                val checked = i == index
                val color by animateColorAsState(
                    if (checked) onThumb else MaterialTheme.colorScheme.onSurfaceVariant,
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "segmentText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .selectable(selected = checked, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(value) })
                        .alpha(if (enabled) 1f else 0.5f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = color,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Ink on light fills, white on dark ones (a phone's own accent can be either). */
fun contentColorOn(fill: Color): Color = if (fill.luminance() > 0.4f) Ink else Color.White
