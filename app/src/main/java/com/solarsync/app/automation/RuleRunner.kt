package com.solarsync.app.automation

import android.util.Log
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.domain.DAY_MS
import com.solarsync.app.domain.RuleConditionKind
import com.solarsync.app.domain.RuleInputs
import com.solarsync.app.domain.RuleState
import com.solarsync.app.domain.SleepDecoder
import com.solarsync.app.domain.evaluateRule
import com.solarsync.app.repository.RuleRepository
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One evaluation tick of every enabled rule. It keeps only the in-memory timers (when a condition first
 * held); the last run time lives in the database, so a cooldown survives a restart.
 */
@Singleton
class RuleRunner @Inject constructor(
    private val rules: RuleRepository,
    private val actions: RuleActions,
    private val repository: SensorRepository,
    private val settings: SettingsRepository
) {

    private val states = ConcurrentHashMap<Long, RuleState>()
    private val lastResults = ConcurrentHashMap<Long, String>()

    /** Runs the rules once. Returns the rules that fired with their result text. */
    suspend fun tick(nowMs: Long = System.currentTimeMillis()): Map<Long, String> = withContext(Dispatchers.Default) {
        val enabled = rules.enabledRules()
        val inputs = inputs(enabled.map { it.condition }.toSet(), nowMs)
        val firing = enabled.filter { rule ->
            val state = states[rule.id] ?: RuleState(lastFiredAt = rule.lastFiredAt)
            val step = evaluateRule(rule, inputs, state, nowMs, lastFiredAtMs = rule.lastFiredAt)
            states[rule.id] = step.state
            if (step.fire) rules.markFired(rule.id, nowMs)
            step.fire
        }
        // Actions run side by side, so one slow webhook doesn't hold up the others or the next tick.
        val results = coroutineScope {
            firing.map { rule ->
                async {
                    try {
                        actions.run(rule, inputs, nowMs)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Rule ${rule.id} action failed", e)
                        "Action failed"
                    }
                }
            }.awaitAll()
        }
        val fired = LinkedHashMap<Long, String>()
        firing.zip(results).forEach { (rule, result) ->
            lastResults[rule.id] = result
            fired[rule.id] = result
        }
        // Forget the timers of rules that were deleted or turned off.
        val alive = enabled.map { it.id }.toSet()
        states.keys.retainAll(alive)
        lastResults.keys.retainAll(alive)
        fired
    }

    fun lastResult(ruleId: Long): String? = lastResults[ruleId]

    /** Steps and sleep are only looked up for rules that ask, as this runs every few seconds. */
    private suspend fun inputs(kinds: Set<RuleConditionKind>, nowMs: Long): RuleInputs {
        val connected = repository.connectionState.value is ConnectionState.Connected
        return RuleInputs(
            heartRate = repository.liveHeartRate.value,
            minutesWithoutSteps = repository.minutesWithoutSteps(),
            connected = connected,
            // The level from before a disconnect may be days old.
            batteryPercent = if (connected) repository.batteryLevel.value else null,
            stepGoalReached = RuleConditionKind.STEP_GOAL in kinds && repository.stepsToday() >= settings.stepGoal.value,
            sleepSynced = RuleConditionKind.NEW_SLEEP in kinds &&
                SleepDecoder.decodeNights(repository.sleepFramesSince(nowMs - 2 * DAY_MS).first()).any { it.date == LocalDate.now() }
        )
    }

    private companion object {
        const val TAG = "RuleRunner"
    }
}
