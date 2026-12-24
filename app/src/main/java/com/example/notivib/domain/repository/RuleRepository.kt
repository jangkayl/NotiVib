package com.example.notivib.domain.repository

import com.example.notivib.domain.model.AlarmRule
import kotlinx.coroutines.flow.Flow

interface RuleRepository {
    fun getRules(): Flow<List<AlarmRule>>
    suspend fun saveRule(rule: AlarmRule)

    /** Merges [rules] by id in one atomic write; a later duplicate id wins. */
    suspend fun saveRules(rules: List<AlarmRule>)
    suspend fun deleteRule(ruleId: String)
}
