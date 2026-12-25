package com.solarsync.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.solarsync.app.ui.theme.LocalSpotlight
import androidx.compose.ui.unit.dp

private const val DISABLED_ALPHA = 0.5f

private val GROUP_SHAPE = RoundedCornerShape(24.dp)
private val ROW_MIN_HEIGHT = 56.dp

/**
 * A group of settings rows: the [title], if any, stands on the ground above one rounded surface, which
 * [SettingsDivider] splits into connected pieces. A collapsible group ([onToggle]) keeps its title inside.
 * Rows add their own horizontal padding.
 */
@Composable
fun SettingsCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    note: String? = null,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Leading icon of a collapsible group's title row. */
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val noteText: @Composable (Modifier) -> Unit = { at ->
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = at)
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (onToggle == null && (title != null || note != null)) {
            Column(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 8.dp)) {
                if (title != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).semantics { heading() }
                        )
                        trailing?.invoke()
                    }
                }
                noteText(Modifier.padding(top = 2.dp))
            }
        }
        Surface(Modifier.fillMaxWidth(), shape = GROUP_SHAPE, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(vertical = 4.dp)) {
                if (onToggle != null) {
                    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onToggle)
                            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                            .heightIn(min = ROW_MIN_HEIGHT)
                            .padding(start = 20.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RowIcon(icon)
                        SectionTitle(title.orEmpty(), modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.rotate(turn)
                        )
                    }
                }
                AnimatedVisibility(visible = expanded) {
                    Column {
                        if (onToggle != null) noteText(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
                        content()
                    }
                }
            }
        }
    }
}

/** A thin gap of ground between two rows of a group, with the rows' inner corners rounded. */
@Composable
fun SettingsDivider() {
    val ground = MaterialTheme.colorScheme.background
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
            .drawWithCache {
                val r = 6.dp.toPx()
                val corner = CornerRadius(r)
                // Even-odd: the outer band minus the rounded ends of the rows above and below.
                val gap = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, -r, size.width, size.height + r))
                    addRoundRect(RoundRect(Rect(0f, -r, size.width, 0f), bottomLeft = corner, bottomRight = corner))
                    addRoundRect(RoundRect(Rect(0f, size.height, size.width, size.height + r), topLeft = corner, topRight = corner))
                }
                onDrawBehind { drawPath(gap, ground) }
            }
    )
}

@Composable
private fun RowIcon(icon: ImageVector?, tint: Color = LocalSpotlight.current.accentInk) {
    if (icon == null) return
    IconChip(icon, color = tint)
    Spacer(Modifier.width(12.dp))
}

@Composable
private fun RowTexts(title: String, subtitle: String?, modifier: Modifier = Modifier, titleColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        RowTexts(title, subtitle, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

/** Number with minus and plus buttons. */
@Composable
fun StepperRow(
    title: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    canMinus: Boolean = true,
    canPlus: Boolean = true,
    icon: ImageVector? = null
) {
    val stacked = LocalDensity.current.fontScale > 1.3f
    val label: @Composable RowScope.() -> Unit = {
        Spacer(Modifier.width(8.dp))
        RowIcon(icon)
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
    val controls: @Composable RowScope.() -> Unit = {
        IconButton(onClick = onMinus, enabled = canMinus) { Icon(Icons.Rounded.Remove, contentDescription = "Decrease $title") }
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 84.dp)
        )
        IconButton(onClick = onPlus, enabled = canPlus) { Icon(Icons.Rounded.Add, contentDescription = "Increase $title") }
    }
    val row = Modifier.fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT).padding(horizontal = 12.dp, vertical = 2.dp)
    if (stacked) {
        Column(modifier) {
            Row(row, verticalAlignment = Alignment.CenterVertically, content = label)
            Row(row, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = controls)
        }
    } else {
        Row(modifier.then(row), verticalAlignment = Alignment.CenterVertically) {
            label()
            controls()
        }
    }
}

/** A title with a segmented choice underneath. */
@Composable
fun <T> ChoiceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            RowTexts(title, subtitle)
        }
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(options, selected, onSelect, enabled = enabled)
    }
}

@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = true,
    icon: ImageVector? = null,
    iconTint: Color = LocalSpotlight.current.accentInk,
    /** The current choice, shown at the row's end. */
    value: String? = null
) {
    // With large text there is no room beside the title, so the value goes under it.
    val under = LocalDensity.current.fontScale > 1.3f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon, iconTint)
        RowTexts(title, subtitle ?: value.takeIf { under }, Modifier.weight(1f), titleColor)
        if (value != null && !under) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 160.dp).padding(start = 12.dp, end = 4.dp)
            )
        }
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun InfoRow(title: String, value: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        // The title is measured first, up to a limit; the value takes the rest and ends at the row's edge.
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.widthIn(max = 210.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
