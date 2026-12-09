package com.solarsync.app.repository

import com.solarsync.app.data.dao.RuleDao
import com.solarsync.app.data.entity.RuleEntity
import com.solarsync.app.domain.Rule
import com.solarsync.app.domain.RuleActionKind
import com.solarsync.app.domain.RuleConditionKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Reads and writes the local automation rules. No Android classes, so it is easy to fake in tests. */
@Singleton
class RuleRepository @Inject constructor(private val dao: RuleDao) {

    val rules: Flow<List<Rule>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun enabledRules(): List<Rule> = dao.getEnabled().map { it.toDomain() }

    /** Inserts a new rule, or updates it when it has an id. Returns the rule id. */
    suspend fun save(rule: Rule): Long =
        if (rule.id == 0L) {
            dao.insert(rule.toEntity())
        } else {
            dao.update(rule.toEntity())
            rule.id
        }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun markFired(id: Long, atMs: Long) = dao.setLastFired(id, atMs)

    private fun RuleEntity.toDomain() = Rule(
        id = id,
        name = name,
        enabled = enabled,
        condition = conditionKind.toCondition(),
        threshold = threshold,
        durationSec = durationSec,
        action = actionKind.toAction(),
        actionText = actionText,
        cooldownMin = cooldownMin,
        lastFiredAt = lastFiredAt
    )

    private fun Rule.toEntity() = RuleEntity(
        id = id,
        name = name,
        enabled = enabled,
        conditionKind = condition.name,
        threshold = threshold,
        durationSec = durationSec,
        actionKind = action.name,
        actionText = actionText,
        cooldownMin = cooldownMin,
        lastFiredAt = lastFiredAt
    )
}

/** Unknown stored names (for example from a future version) fall back to the first safe choice. */
internal fun String.toCondition(): RuleConditionKind =
    RuleConditionKind.entries.firstOrNull { it.name == this } ?: RuleConditionKind.HR_ABOVE

internal fun String.toAction(): RuleActionKind =
    RuleActionKind.entries.firstOrNull { it.name == this } ?: RuleActionKind.WATCH_ALERT
