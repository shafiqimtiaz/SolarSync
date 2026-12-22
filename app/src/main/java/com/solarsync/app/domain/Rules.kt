package com.solarsync.app.domain

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToLong

/** What a rule watches. A [onceADay] rule runs the first time its condition holds each day, instead of after a cooldown. */
enum class RuleConditionKind(val label: String, val onceADay: Boolean = false) {
    HR_ABOVE("Heart rate above"),
    HR_BELOW("Heart rate below"),
    NO_STEPS("Minutes without steps"),
    DISCONNECTED("Watch disconnected"),
    STEP_GOAL("Step goal reached", onceADay = true),
    BATTERY_BELOW("Watch battery below"),
    NEW_SLEEP("New sleep synced", onceADay = true)
}

/** What a rule does when its condition holds long enough. */
enum class RuleActionKind(val label: String) {
    WATCH_ALERT("Alert on watch"),
    WEBHOOK("Call webhook"),
    DND_ON("Turn on Do Not Disturb"),
    DND_OFF("Turn off Do Not Disturb"),
    RING_PHONE("Ring this phone")
}

/** A local automation rule. [threshold] is bpm for heart-rate rules, minutes for the step rule and percent for the battery rule. */
data class Rule(
    val id: Long = 0,
    val name: String,
    val enabled: Boolean = true,
    val condition: RuleConditionKind,
    val threshold: Int,
    /** The condition must hold this long before the action runs. */
    val durationSec: Int,
    val action: RuleActionKind,
    /** Alert text, or the webhook event name. */
    val actionText: String = "",
    val cooldownMin: Int,
    val lastFiredAt: Long = 0
)

/** What the phone sees right now. All fields are optional so a missing sensor never fires a rule. */
data class RuleInputs(
    val heartRate: Int? = null,
    val minutesWithoutSteps: Int = 0,
    val connected: Boolean = true,
    val batteryPercent: Int? = null,
    val stepGoalReached: Boolean = false,
    /** A night that ended today is on this phone. */
    val sleepSynced: Boolean = false
)

fun ruleMatches(rule: Rule, inputs: RuleInputs): Boolean = when (rule.condition) {
    RuleConditionKind.HR_ABOVE -> inputs.heartRate?.let { it > rule.threshold } == true
    RuleConditionKind.HR_BELOW -> inputs.heartRate?.let { it < rule.threshold } == true
    RuleConditionKind.NO_STEPS -> inputs.minutesWithoutSteps >= rule.threshold
    RuleConditionKind.DISCONNECTED -> !inputs.connected
    RuleConditionKind.STEP_GOAL -> inputs.stepGoalReached
    RuleConditionKind.BATTERY_BELOW -> inputs.batteryPercent?.let { it < rule.threshold } == true
    RuleConditionKind.NEW_SLEEP -> inputs.sleepSynced
}

/** Per-rule memory while the app runs: when the condition first held, and when the action last ran. */
data class RuleState(val trueSinceMs: Long? = null, val lastFiredAt: Long = 0)

data class RuleStep(val state: RuleState, val fire: Boolean)

/**
 * One evaluation tick. [fire] is true when the condition has held for the rule's duration and the
 * cooldown since the last run has passed. A condition that goes false clears the timer.
 */
fun evaluateRule(
    rule: Rule,
    inputs: RuleInputs,
    state: RuleState,
    nowMs: Long,
    lastFiredAtMs: Long = state.lastFiredAt,
    zone: ZoneId = ZoneId.systemDefault()
): RuleStep {
    val matches = ruleMatches(rule, inputs)
    val since = if (matches) (state.trueSinceMs ?: nowMs) else null
    if (!matches) return RuleStep(RuleState(null, lastFiredAtMs), fire = false)

    val heldLongEnough = nowMs - (since ?: nowMs) >= rule.durationSec * 1000L
    fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val cooldownPassed = lastFiredAtMs <= 0 ||
        if (rule.condition.onceADay) day(lastFiredAtMs) != day(nowMs) else nowMs - lastFiredAtMs >= rule.cooldownMin * 60_000L
    return if (heldLongEnough && cooldownPassed) {
        RuleStep(RuleState(since, nowMs), fire = true)
    } else {
        RuleStep(RuleState(since, lastFiredAtMs), fire = false)
    }
}

/** The JSON body sent to a webhook: a small, stable shape that Home Assistant, ntfy and IFTTT can read. */
fun webhookPayload(event: String, heartRate: Int?, atMs: Long, note: String = ""): String {
    val safeEvent = jsonString(event)
    val safeNote = jsonString(note)
    return buildString {
        append('{')
        append("\"event\":").append(safeEvent)
        append(",\"source\":\"SolarSync\"")
        if (heartRate != null) append(",\"hr\":").append(heartRate)
        append(",\"timestamp\":").append(atMs)
        append(",\"sentAt\":\"").append(isoFromMillis(atMs)).append('"')
        if (note.isNotEmpty()) append(",\"note\":").append(safeNote)
        append('}')
    }
}

private fun isoFromMillis(ms: Long): String =
    Instant.ofEpochMilli(ms).toString()

/** Escapes a string for JSON. Keeps the payload valid for any user-typed name. */
fun jsonString(value: String): String = buildString {
    append('"')
    value.forEach { c ->
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append(String.format(Locale.US, "\\u%04x", c.code)) else append(c)
        }
    }
    append('"')
}

/** "8,000 steps" style numbers for rule summaries. */
fun ruleThresholdText(rule: Rule): String = when (rule.condition) {
    RuleConditionKind.HR_ABOVE, RuleConditionKind.HR_BELOW -> "${rule.threshold} bpm"
    RuleConditionKind.NO_STEPS -> "${rule.threshold} min"
    RuleConditionKind.BATTERY_BELOW -> "${rule.threshold}%"
    RuleConditionKind.DISCONNECTED, RuleConditionKind.STEP_GOAL, RuleConditionKind.NEW_SLEEP -> ""
}

/** Seconds as a short "30 s" / "5 min" label. */
fun durationSecondsText(seconds: Int): String = when {
    seconds < 60 -> "$seconds s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "${seconds / 60} min ${seconds % 60} s"
}

/** Minutes left of the cooldown, rounded up; 0 when the rule may run. */
fun cooldownRemainingMin(lastFiredAtMs: Long, cooldownMin: Int, nowMs: Long): Int {
    if (lastFiredAtMs <= 0 || cooldownMin <= 0) return 0
    val left = cooldownMin * 60_000L - (nowMs - lastFiredAtMs)
    return if (left <= 0) 0 else (left / 60_000.0).roundToLong().toInt().coerceAtLeast(1)
}
