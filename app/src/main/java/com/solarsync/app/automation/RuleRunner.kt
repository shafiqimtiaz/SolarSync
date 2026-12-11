package com.solarsync.app.automation

import android.util.Log
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.domain.RuleInputs
import com.solarsync.app.domain.RuleState
import com.solarsync.app.domain.evaluateRule
import com.solarsync.app.repository.RuleRepository
import com.solarsync.app.repository.SensorRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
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
    private val repository: SensorRepository
) {

    private val states = ConcurrentHashMap<Long, RuleState>()
    private val lastResults = ConcurrentHashMap<Long, String>()

    /** Runs the rules once. Returns the rules that fired with their result text. */
    suspend fun tick(nowMs: Long = System.currentTimeMillis()): Map<Long, String> = withContext(Dispatchers.Default) {
        val enabled = rules.enabledRules()
        val inputs = inputs()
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

    private suspend fun inputs(): RuleInputs {
        val connected = repository.connectionState.value is ConnectionState.Connected
        return RuleInputs(
            heartRate = repository.liveHeartRate.value,
            minutesWithoutSteps = repository.minutesWithoutSteps(),
            connected = connected
        )
    }

    private companion object {
        const val TAG = "RuleRunner"
    }
}
