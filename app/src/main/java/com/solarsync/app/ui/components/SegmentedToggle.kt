package com.solarsync.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.Ink


/** Single-choice toggle, e.g. Day / Week / Month: an inked pill track with the chosen option filled in [accent]. */
@Composable
fun <T> SegmentedToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val ink = MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = PopShadow, bottom = PopShadow)
            .popShadow(CircleShape, PopShadow, MaterialTheme.colorScheme.scrim)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(PopBorder, ink, CircleShape)
            .padding(4.dp)
            .selectableGroup()
    ) {
        options.forEach { (value, label) ->
            val checked = value == selected
            val fill by animateColorAsState(if (checked) accent else Color.Transparent, label = "segment")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .selectable(selected = checked, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(value) })
                    .alpha(if (enabled) 1f else 0.5f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (checked) contentColorOn(accent) else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

/** Ink on light fills, white on dark ones (a phone's own accent can be either). */
fun contentColorOn(fill: Color): Color = if (fill.luminance() > 0.4f) Ink else Color.White
