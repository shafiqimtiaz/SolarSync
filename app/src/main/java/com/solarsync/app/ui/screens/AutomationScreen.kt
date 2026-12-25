package com.solarsync.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.ui.theme.AA_UI
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.ui.theme.ensureContrast
import com.solarsync.app.domain.MacroAction
import com.solarsync.app.domain.Rule
import com.solarsync.app.domain.RuleActionKind
import com.solarsync.app.domain.RuleConditionKind
import com.solarsync.app.domain.durationSecondsText
import com.solarsync.app.domain.ruleThresholdText
import com.solarsync.app.domain.webhookPayload
import com.solarsync.app.ui.components.*
import com.solarsync.app.viewmodel.AutomationViewModel
import com.solarsync.app.viewmodel.AutomationViewModel.MacroButton

@Composable
fun AutomationScreen(
    onBack: () -> Unit,
    viewModel: AutomationViewModel = hiltViewModel()
) {
    val rules by viewModel.ruleList.collectAsStateWithLifecycle()
    val webhookUrl by viewModel.webhookUrl.collectAsStateWithLifecycle()
    val headerName by viewModel.webhookHeaderName.collectAsStateWithLifecycle()
    val headerValue by viewModel.webhookHeaderValue.collectAsStateWithLifecycle()
    val webhookStatus by viewModel.webhookStatus.collectAsStateWithLifecycle()
    val testing by viewModel.testing.collectAsStateWithLifecycle()
    val macroEnabled by viewModel.macroEnabled.collectAsStateWithLifecycle()
    val macroPlay by viewModel.macroPlayPause.collectAsStateWithLifecycle()
    val macroNext by viewModel.macroNext.collectAsStateWithLifecycle()
    val macroPrev by viewModel.macroPrevious.collectAsStateWithLifecycle()

    var dndAccess by remember { mutableStateOf(viewModel.hasDndAccess()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { dndAccess = viewModel.hasDndAccess() }

    AutomationContent(
        rules = rules,
        webhookUrl = webhookUrl,
        headerName = headerName,
        headerValue = headerValue,
        webhookStatus = webhookStatus,
        testing = testing,
        dndAccess = dndAccess,
        macroEnabled = macroEnabled,
        macroPlayPause = macroPlay,
        macroNext = macroNext,
        macroPrevious = macroPrev,
        onBack = onBack,
        onSetWebhookUrl = viewModel::setWebhookUrl,
        onSetHeaderName = viewModel::setWebhookHeaderName,
        onSetHeaderValue = viewModel::setWebhookHeaderValue,
        onTestWebhook = viewModel::testWebhook,
        onOpenDndAccess = viewModel::openDndAccess,
        onSetMacroEnabled = viewModel::setMacroEnabled,
        onSetMacroButton = viewModel::setMacroButton,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onSetRuleEnabled = viewModel::setRuleEnabled
    )
}

@Composable
fun AutomationContent(
    rules: List<Rule>,
    webhookUrl: String,
    headerName: String,
    headerValue: String,
    webhookStatus: String?,
    testing: Boolean,
    dndAccess: Boolean,
    macroEnabled: Boolean,
    macroPlayPause: String,
    macroNext: String,
    macroPrevious: String,
    onBack: () -> Unit = {},
    onSetWebhookUrl: (String) -> Unit = {},
    onSetHeaderName: (String) -> Unit = {},
    onSetHeaderValue: (String) -> Unit = {},
    onTestWebhook: () -> Unit = {},
    onOpenDndAccess: () -> Unit = {},
    onSetMacroEnabled: (Boolean) -> Unit = {},
    onSetMacroButton: (MacroButton, MacroAction) -> Unit = { _, _ -> },
    onSave: (Rule) -> Unit = {},
    onDelete: (Long) -> Unit = {},
    onSetRuleEnabled: (Rule, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var editing by remember { mutableStateOf<Rule?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }

    if (creating || editing != null) {
        RuleEditorSheet(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { rule -> onSave(rule); creating = false; editing = null },
            onDelete = { id -> onDelete(id); creating = false; editing = null }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Automation", onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (rules.isEmpty()) {
                item(key = "rules-empty", contentType = "text") { NoRules() }
                items(EXAMPLES, key = { it.name }, contentType = { "example" }) { example ->
                    RuleCard(example, onClick = { editing = example }, clickLabel = "Use this example")
                }
            } else {
                items(rules, key = { it.id }, contentType = { "rule" }) { rule ->
                    Box(listMotion()) {
                        RuleCard(rule, onClick = { editing = rule }, onEnabledChange = { onSetRuleEnabled(rule, it) })
                    }
                }
            }
            item(key = "rules-add", contentType = "button") {
                Button(
                    onClick = { creating = true },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("New rule")
                }
            }
            item(key = "note", contentType = "text") {
                Text(
                    "Rules run while the watch is connected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
            }

            if (!dndAccess) {
                item(key = "dnd", contentType = "card") {
                    SettingsCard {
                        ActionRow(
                            "Allow Do Not Disturb access", onClick = onOpenDndAccess,
                            subtitle = "Needed for DND actions",
                            titleColor = MaterialTheme.colorScheme.primary,
                            icon = Icons.Rounded.DoNotDisturbOn
                        )
                    }
                }
            }

            item(key = "webhook", contentType = "card") {
                WebhookCard(
                    url = webhookUrl, headerName = headerName, headerValue = headerValue,
                    status = webhookStatus, testing = testing,
                    onUrl = onSetWebhookUrl, onHeaderName = onSetHeaderName,
                    onHeaderValue = onSetHeaderValue, onTest = onTestWebhook
                )
            }

            item(key = "macro", contentType = "card") {
                MacroCard(
                    enabled = macroEnabled,
                    playPause = MacroAction.fromName(macroPlayPause),
                    next = MacroAction.fromName(macroNext),
                    previous = MacroAction.fromName(macroPrevious),
                    onEnabled = onSetMacroEnabled,
                    onPlayPause = { onSetMacroButton(MacroButton.PLAY_PAUSE, it) },
                    onNext = { onSetMacroButton(MacroButton.NEXT, it) },
                    onPrevious = { onSetMacroButton(MacroButton.PREVIOUS, it) }
                )
            }
        }
    }
}

/** Three starting points. Id 0 makes the editor treat a tapped one as a new rule. */
private val EXAMPLES = listOf(
    Rule(name = "Heart alert", condition = RuleConditionKind.HR_ABOVE, threshold = 120, durationSec = 30, action = RuleActionKind.WATCH_ALERT, cooldownMin = 15),
    Rule(name = "Move break", condition = RuleConditionKind.NO_STEPS, threshold = 45, durationSec = 0, action = RuleActionKind.WATCH_ALERT, cooldownMin = 60),
    Rule(name = "Charge the watch", condition = RuleConditionKind.BATTERY_BELOW, threshold = 20, durationSec = 0, action = RuleActionKind.RING_PHONE, cooldownMin = DAY_MIN)
)

@Composable
private fun NoRules() {
    val spot = LocalSpotlight.current
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(spot.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = spot.onAccent, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text("No rules yet", style = SpotType.headline, color = spot.text, modifier = Modifier.semantics { heading() })
        Text("Start with an example", style = SpotType.label, color = spot.muted)
    }
}

/** A rule as a small flow: name, then what sets it off and what it does. An example has no switch. */
@Composable
private fun RuleCard(
    rule: Rule,
    onClick: () -> Unit,
    clickLabel: String = "Edit rule",
    onEnabledChange: ((Boolean) -> Unit)? = null
) {
    val spot = LocalSpotlight.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SpotRadius))
            .background(spot.card)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 16.dp, top = 10.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                rule.name,
                style = MaterialTheme.typography.titleMedium,
                color = spot.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            if (onEnabledChange != null) {
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onEnabledChange,
                    modifier = Modifier.semantics { contentDescription = "${rule.name} on" }
                )
            } else {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = spot.accentInk)
            }
        }
        val said = "When ${conditionSummary(rule)}, then ${actionSummary(rule)}"
        FlowRow(
            modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics { contentDescription = said },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            FlowChip(conditionIcon(rule.condition), conditionChip(rule))
            // The arrow stays with the action when the line wraps.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = spot.muted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                FlowChip(actionIcon(rule.action), shortAction(rule.action))
            }
        }
        if (onEnabledChange != null) {
            Text(
                ruleFootnote(rule),
                style = SpotType.foot,
                color = spot.muted,
                modifier = Modifier.padding(top = 10.dp).clearAndSetSemantics {}
            )
        }
    }
}

@Composable
private fun FlowChip(icon: ImageVector, text: String) {
    val spot = LocalSpotlight.current
    Row(
        modifier = Modifier.clip(CircleShape).background(spot.tile).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = ensureContrast(spot.accentInk, listOf(spot.tile), AA_UI, spot.text), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = SpotType.strong, color = spot.text)
    }
}

private fun conditionIcon(kind: RuleConditionKind): ImageVector = when (kind) {
    RuleConditionKind.HR_ABOVE, RuleConditionKind.HR_BELOW -> Icons.Rounded.Favorite
    RuleConditionKind.NO_STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    RuleConditionKind.DISCONNECTED -> Icons.Rounded.BluetoothDisabled
    RuleConditionKind.STEP_GOAL -> Icons.Rounded.EmojiEvents
    RuleConditionKind.BATTERY_BELOW -> Icons.Rounded.BatteryAlert
    RuleConditionKind.NEW_SLEEP -> Icons.Rounded.Bedtime
}

private fun actionIcon(kind: RuleActionKind): ImageVector = when (kind) {
    RuleActionKind.WATCH_ALERT -> Icons.Rounded.Watch
    RuleActionKind.WEBHOOK -> Icons.Rounded.Link
    RuleActionKind.DND_ON -> Icons.Rounded.DoNotDisturbOn
    RuleActionKind.DND_OFF -> Icons.Rounded.DoNotDisturbOff
    RuleActionKind.RING_PHONE -> Icons.Rounded.RingVolume
}

private fun conditionChip(rule: Rule): String = when (rule.condition) {
    RuleConditionKind.HR_ABOVE -> "Above ${ruleThresholdText(rule)}"
    RuleConditionKind.HR_BELOW -> "Below ${ruleThresholdText(rule)}"
    RuleConditionKind.NO_STEPS -> "Still ${ruleThresholdText(rule)}"
    RuleConditionKind.BATTERY_BELOW -> "Below ${ruleThresholdText(rule)}"
    else -> shortCondition(rule.condition)
}

/** The message, how long it must hold and the pause between runs. */
private fun ruleFootnote(rule: Rule): String = listOfNotNull(
    rule.actionText.takeIf { it.isNotBlank() }?.let { "\"$it\"" },
    rule.durationSec.takeIf { it > 0 && !rule.condition.onceADay }?.let { "after ${durationSecondsText(it)}" },
    when {
        rule.condition.onceADay -> "once a day"
        rule.cooldownMin == DAY_MIN -> "at most daily"
        else -> "pause ${rule.cooldownMin} min"
    }
).joinToString(" · ").replaceFirstChar { it.uppercase() }

internal fun conditionSummary(rule: Rule): String = when (rule.condition) {
    RuleConditionKind.DISCONNECTED, RuleConditionKind.STEP_GOAL, RuleConditionKind.NEW_SLEEP -> rule.condition.label
    else -> {
        val held = if (rule.durationSec > 0) " for ${durationSecondsText(rule.durationSec)}" else ""
        "${rule.condition.label} ${ruleThresholdText(rule)}$held"
    }
}

internal fun actionSummary(rule: Rule): String {
    val text = rule.actionText.takeIf { it.isNotBlank() }?.let { " \"$it\"" } ?: ""
    val repeats = when {
        rule.condition.onceADay -> "once a day"
        rule.cooldownMin == DAY_MIN -> "repeats after 1 day"
        else -> "repeats after ${rule.cooldownMin} min"
    }
    return "${rule.action.label}$text · $repeats"
}

@Composable
private fun WebhookCard(
    url: String,
    headerName: String,
    headerValue: String,
    status: String?,
    testing: Boolean,
    onUrl: (String) -> Unit,
    onHeaderName: (String) -> Unit,
    onHeaderValue: (String) -> Unit,
    onTest: () -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Webhook", expanded = open, onToggle = { open = !open }, icon = Icons.Rounded.Link) {
        var showExample by rememberSaveable { mutableStateOf(false) }
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                "Sends event, time and heart rate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = url,
                onValueChange = onUrl,
                label = { Text("HTTPS address") },
                singleLine = true,
                placeholder = { Text("https://example.com/hook") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = headerName,
                    onValueChange = onHeaderName,
                    label = { Text("Header") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = headerValue,
                    onValueChange = onHeaderValue,
                    label = { Text("Value") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onTest, enabled = !testing, shape = CircleShape) {
                    Text(if (testing) "Sending..." else "Send test")
                }
                TextButton(onClick = { showExample = !showExample }) {
                    Text(if (showExample) "Hide example" else "Show example")
                }
            }
            if (status != null) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (showExample) {
                // One field per line, scrolled sideways rather than broken inside a word.
                val json = webhookPayload("high_heart_rate", 118, EXAMPLE_TIME_MS, "High heart rate")
                    .removeSurrounding("{", "}").replace(",\"", ",\n  \"")
                Text(
                    "{\n  $json\n}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = false,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LocalSpotlight.current.tile)
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp)
                )
                Text(
                    "Header: bearer token or ntfy topic",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun MacroCard(
    enabled: Boolean,
    playPause: MacroAction,
    next: MacroAction,
    previous: MacroAction,
    onEnabled: (Boolean) -> Unit,
    onPlayPause: (MacroAction) -> Unit,
    onNext: (MacroAction) -> Unit,
    onPrevious: (MacroAction) -> Unit
) {
    SettingsCard("Macro pad", note = "Music buttons, when nothing plays") {
        SwitchRow("Macro mode", enabled, onEnabled, icon = Icons.Rounded.TouchApp)
        if (enabled) {
            SettingsDivider()
            MacroChoice("Play/Pause", playPause, onPlayPause)
            MacroChoice("Next", next, onNext)
            MacroChoice("Previous", previous, onPrevious)
        }
    }
}

@Composable
private fun MacroChoice(title: String, selected: MacroAction, onSelect: (MacroAction) -> Unit) =
    ChipChoice(title, MacroAction.entries.map { it to it.shortLabel }, selected, onSelect)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipChoice(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    icon: ((T) -> ImageVector)? = null
) {
    val spot = LocalSpotlight.current
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (option, label) ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(label) },
                    leadingIcon = icon?.let { { Icon(it(option), contentDescription = null, modifier = Modifier.size(18.dp)) } },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = spot.selected,
                        selectedLabelColor = spot.onSelected,
                        selectedLeadingIconColor = spot.onSelected
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditorSheet(
    initial: Rule?,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: (Long) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        RuleEditor(initial, onSave, onDelete)
    }
}

@Composable
internal fun RuleEditor(initial: Rule?, onSave: (Rule) -> Unit, onDelete: (Long) -> Unit) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var condition by rememberSaveable(initial?.id) { mutableStateOf(initial?.condition ?: RuleConditionKind.HR_ABOVE) }
    var threshold by rememberSaveable(initial?.id) { mutableIntStateOf(initial?.threshold ?: 120) }
    var duration by rememberSaveable(initial?.id) { mutableIntStateOf(initial?.durationSec ?: 30) }
    var action by rememberSaveable(initial?.id) { mutableStateOf(initial?.action ?: RuleActionKind.WATCH_ALERT) }
    var actionText by rememberSaveable(initial?.id) { mutableStateOf(initial?.actionText ?: "") }
    var cooldown by rememberSaveable(initial?.id) { mutableIntStateOf(initial?.cooldownMin ?: 15) }

    // Rows bring their own 20 dp; the loose pieces add it themselves so every edge lines up.
    val inset = Modifier.padding(horizontal = 20.dp)
    val new = initial == null || initial.id == 0L
    LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "title") {
            Text(
                if (new) "New rule" else "Edit rule",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = inset
            )
        }
        item(key = "name") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = inset.fillMaxWidth()
            )
        }
        item(key = "when") {
            ChipChoice(
                title = "When",
                options = RuleConditionKind.entries.map { it to shortCondition(it) },
                selected = condition,
                icon = ::conditionIcon,
                onSelect = { picked ->
                    condition = picked
                    threshold = when (picked) {
                        RuleConditionKind.NO_STEPS -> 30
                        RuleConditionKind.BATTERY_BELOW -> 20
                        else -> threshold.coerceIn(40, 220)
                    }
                    // A battery stays low until it is charged, so the usual cooldown would nag all night.
                    cooldown = if (picked == RuleConditionKind.BATTERY_BELOW) DAY_MIN else 15
                }
            )
        }
        thresholdRange(condition)?.let { range ->
            item(key = "threshold") {
                StepperRow(
                    title = when (condition) {
                        RuleConditionKind.NO_STEPS -> "Minutes"
                        RuleConditionKind.BATTERY_BELOW -> "Battery"
                        else -> "Heart rate"
                    },
                    value = when (condition) {
                        RuleConditionKind.NO_STEPS -> "$threshold min"
                        RuleConditionKind.BATTERY_BELOW -> "$threshold%"
                        else -> "$threshold bpm"
                    },
                    onMinus = { threshold = (threshold - 5).coerceIn(range) },
                    onPlus = { threshold = (threshold + 5).coerceIn(range) }
                )
            }
        }
        if (!condition.onceADay) {
            item(key = "duration") {
                ChoiceRow(
                    title = "For at least",
                    options = listOf(0 to "Now", 30 to "30 s", 60 to "1 min", 300 to "5 min"),
                    selected = duration,
                    onSelect = { duration = it }
                )
            }
        }
        item(key = "action") {
            ChipChoice(
                title = "Then",
                options = RuleActionKind.entries.map { it to shortAction(it) },
                selected = action,
                icon = ::actionIcon,
                onSelect = { action = it }
            )
        }
        if (action == RuleActionKind.WATCH_ALERT || action == RuleActionKind.WEBHOOK) {
            item(key = "text") {
                OutlinedTextField(
                    value = actionText,
                    onValueChange = { actionText = it },
                    label = { Text(if (action == RuleActionKind.WATCH_ALERT) "Message on the watch" else "Event name in the JSON") },
                    singleLine = true,
                    modifier = inset.fillMaxWidth()
                )
            }
        }
        if (!condition.onceADay) {
            item(key = "cooldown") {
                ChoiceRow(
                    title = "Pause between runs",
                    options = listOf(5 to "5 min", 15 to "15 min", 30 to "30 min", 60 to "60 min", DAY_MIN to "1 day"),
                    selected = cooldown,
                    onSelect = { cooldown = it }
                )
            }
        }
        item(key = "buttons") {
            Row(
                modifier = inset
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        onSave(
                            Rule(
                                id = initial?.id ?: 0,
                                name = name.trim().ifBlank { "Rule" },
                                enabled = initial?.enabled ?: true,
                                condition = condition,
                                threshold = threshold,
                                durationSec = if (condition.onceADay) 0 else duration,
                                action = action,
                                actionText = actionText.trim(),
                                cooldownMin = cooldown,
                                lastFiredAt = initial?.takeIf { it.condition == condition }?.lastFiredAt ?: 0
                            )
                        )
                    },
                    shape = CircleShape
                ) { Text("Save") }
                if (initial != null && !new) {
                    TextButton(onClick = { onDelete(initial.id) }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

private const val DAY_MIN = 24 * 60
private const val EXAMPLE_TIME_MS = 1_765_300_000_000L

/** What the threshold can be set to, or null for a condition without one. */
private fun thresholdRange(kind: RuleConditionKind): IntRange? = when (kind) {
    RuleConditionKind.HR_ABOVE, RuleConditionKind.HR_BELOW -> 40..220
    RuleConditionKind.NO_STEPS -> 5..180
    RuleConditionKind.BATTERY_BELOW -> 5..95
    RuleConditionKind.DISCONNECTED, RuleConditionKind.STEP_GOAL, RuleConditionKind.NEW_SLEEP -> null
}

private fun shortCondition(kind: RuleConditionKind): String = when (kind) {
    RuleConditionKind.HR_ABOVE -> "HR high"
    RuleConditionKind.HR_BELOW -> "HR low"
    RuleConditionKind.NO_STEPS -> "No steps"
    RuleConditionKind.DISCONNECTED -> "Lost watch"
    RuleConditionKind.STEP_GOAL -> "Step goal"
    RuleConditionKind.BATTERY_BELOW -> "Low battery"
    RuleConditionKind.NEW_SLEEP -> "New sleep"
}

private fun shortAction(kind: RuleActionKind): String = when (kind) {
    RuleActionKind.WATCH_ALERT -> "Watch alert"
    RuleActionKind.WEBHOOK -> "Webhook"
    RuleActionKind.DND_ON -> "DND on"
    RuleActionKind.DND_OFF -> "DND off"
    RuleActionKind.RING_PHONE -> "Ring phone"
}
