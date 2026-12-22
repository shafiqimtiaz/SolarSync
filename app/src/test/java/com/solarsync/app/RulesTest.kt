package com.solarsync.app

import com.solarsync.app.domain.MacroAction
import com.solarsync.app.domain.Rule
import com.solarsync.app.domain.RuleActionKind
import com.solarsync.app.domain.RuleConditionKind
import com.solarsync.app.domain.RuleInputs
import com.solarsync.app.domain.RuleState
import com.solarsync.app.domain.cooldownRemainingMin
import com.solarsync.app.domain.durationSecondsText
import com.solarsync.app.domain.evaluateRule
import com.solarsync.app.domain.jsonString
import com.solarsync.app.domain.webhookPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {

    private fun rule(
        condition: RuleConditionKind = RuleConditionKind.HR_ABOVE,
        threshold: Int = 120,
        durationSec: Int = 30,
        cooldownMin: Int = 15
    ) = Rule(
        name = "High heart rate",
        condition = condition,
        threshold = threshold,
        durationSec = durationSec,
        action = RuleActionKind.WATCH_ALERT,
        cooldownMin = cooldownMin
    )

    @Test
    fun heartRateAboveFiresOnlyAfterTheDuration() {
        val r = rule()
        val t0 = 1_000_000L
        val first = evaluateRule(r, RuleInputs(heartRate = 130), RuleState(), t0)
        assertFalse(first.fire)

        assertFalse(evaluateRule(r, RuleInputs(heartRate = 130), first.state, t0 + 10_000).fire)
        assertTrue(evaluateRule(r, RuleInputs(heartRate = 130), first.state, t0 + 30_000).fire)
    }

    @Test
    fun heartRateBelowUsesTheSameShape() {
        val r = rule(condition = RuleConditionKind.HR_BELOW, threshold = 50, durationSec = 0)
        assertTrue(evaluateRule(r, RuleInputs(heartRate = 45), RuleState(), 10_000).fire)
        assertFalse(evaluateRule(r, RuleInputs(heartRate = 60), RuleState(), 10_000).fire)
    }

    @Test
    fun missingHeartRateNeverFires() {
        val r = rule(durationSec = 0)
        assertFalse(evaluateRule(r, RuleInputs(heartRate = null), RuleState(), 10_000).fire)
    }

    @Test
    fun aBrokenConditionClearsTheTimer() {
        val r = rule()
        val t0 = 2_000_000L
        val held = evaluateRule(r, RuleInputs(heartRate = 130), RuleState(), t0)
        val dropped = evaluateRule(r, RuleInputs(heartRate = 90), held.state, t0 + 20_000)
        assertFalse(dropped.fire)
        assertEquals(null, dropped.state.trueSinceMs)

        // The clock starts again from the new first moment.
        val again = evaluateRule(r, RuleInputs(heartRate = 130), dropped.state, t0 + 25_000)
        assertFalse(evaluateRule(r, RuleInputs(heartRate = 130), again.state, t0 + 40_000).fire)
        assertTrue(evaluateRule(r, RuleInputs(heartRate = 130), again.state, t0 + 55_000).fire)
    }

    @Test
    fun cooldownBlocksARepetition() {
        val r = rule(durationSec = 0, cooldownMin = 15)
        val t0 = 3_000_000L
        val fired = evaluateRule(r, RuleInputs(heartRate = 130), RuleState(), t0)
        assertTrue(fired.fire)

        assertFalse(evaluateRule(r, RuleInputs(heartRate = 130), fired.state, t0 + 60_000).fire)
        assertTrue(evaluateRule(r, RuleInputs(heartRate = 130), fired.state, t0 + 15 * 60_000L).fire)
    }

    @Test
    fun stepRuleUsesMinutes() {
        val r = rule(condition = RuleConditionKind.NO_STEPS, threshold = 30, durationSec = 0)
        assertFalse(evaluateRule(r, RuleInputs(minutesWithoutSteps = 29), RuleState(), 10_000).fire)
        assertTrue(evaluateRule(r, RuleInputs(minutesWithoutSteps = 31), RuleState(), 10_000).fire)
    }

    @Test
    fun disconnectRuleNeedsOnlyTheLink() {
        val r = rule(condition = RuleConditionKind.DISCONNECTED, threshold = 0, durationSec = 30)
        val t0 = 4_000_000L
        val started = evaluateRule(r, RuleInputs(connected = false), RuleState(), t0)
        assertFalse(started.fire)
        assertTrue(evaluateRule(r, RuleInputs(connected = false), started.state, t0 + 30_000).fire)
        assertFalse(evaluateRule(r, RuleInputs(connected = true), started.state, t0 + 60_000).fire)
    }

    @Test
    fun stepGoalAndNewSleepRunOnceADay() {
        val utc = java.time.ZoneOffset.UTC
        val evening = 20 * 3_600_000L
        listOf(
            RuleConditionKind.STEP_GOAL to RuleInputs(stepGoalReached = true),
            RuleConditionKind.NEW_SLEEP to RuleInputs(sleepSynced = true)
        ).forEach { (kind, inputs) ->
            val r = rule(condition = kind, durationSec = 0, cooldownMin = 5)
            assertFalse(evaluateRule(r, RuleInputs(), RuleState(), evening, zone = utc).fire)
            val fired = evaluateRule(r, inputs, RuleState(), evening, zone = utc)
            assertTrue(fired.fire)
            assertFalse(evaluateRule(r, inputs, fired.state, evening + 3 * 3_600_000L, zone = utc).fire)
            assertTrue(evaluateRule(r, inputs, fired.state, evening + 5 * 3_600_000L, zone = utc).fire)
        }
    }

    @Test
    fun batteryRuleNeedsAKnownLevelBelowTheLimit() {
        val r = rule(condition = RuleConditionKind.BATTERY_BELOW, threshold = 20, durationSec = 0)
        assertTrue(evaluateRule(r, RuleInputs(batteryPercent = 19), RuleState(), 10_000).fire)
        assertFalse(evaluateRule(r, RuleInputs(batteryPercent = 20), RuleState(), 10_000).fire)
        assertFalse(evaluateRule(r, RuleInputs(batteryPercent = null), RuleState(), 10_000).fire)
    }

    @Test
    fun webhookPayloadHasTheStandardShape() {
        val payload = webhookPayload("high_heart_rate", 118, 1_765_300_000_000)
        assertTrue(payload.startsWith("{\"event\":\"high_heart_rate\""))
        assertTrue(payload.contains("\"source\":\"SolarSync\""))
        assertTrue(payload.contains("\"hr\":118"))
        assertTrue(payload.contains("\"timestamp\":1765300000000"))
        assertTrue(payload.endsWith("}"))
        assertFalse(payload.contains("\"note\""))
    }

    @Test
    fun webhookPayloadEscapesUserText() {
        val payload = webhookPayload("event\"with quote", null, 1L, "line\nbreak")
        assertTrue(payload.contains("\"event\":\"event\\\"with quote\""))
        assertTrue(payload.contains("\"note\":\"line\\nbreak\""))
    }

    @Test
    fun jsonStringKeepsControlCharactersValid() {
        assertEquals("\"a\\u0001b\"", jsonString("a\u0001b"))
        assertEquals("\"back\\\\slash\"", jsonString("back\\slash"))
    }

    @Test
    fun labelsAreReadable() {
        assertEquals("30 s", durationSecondsText(30))
        assertEquals("5 min", durationSecondsText(300))
        assertEquals(0, cooldownRemainingMin(0, 15, 1_000))
        assertEquals(15, cooldownRemainingMin(1_000, 15, 2_000))
        assertEquals(MacroAction.NONE, MacroAction.fromName("something-old"))
        assertEquals(MacroAction.CAMERA, MacroAction.fromName("CAMERA"))
    }
}
