package com.example.notivib.domain.usecase

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.repository.RuleRepository
import kotlinx.coroutines.flow.firstOrNull
import com.example.notivib.domain.model.isActiveAt
import com.example.notivib.domain.util.NowProvider
import java.time.LocalDateTime
import javax.inject.Inject

sealed class EvaluationResult {
    data class TriggerAlarm(val rule: AlarmRule, val matchedKeywords: List<String> = emptyList()) : EvaluationResult()
    data class Mute(val rule: AlarmRule) : EvaluationResult()
    object Ignore : EvaluationResult()
}

class EvaluateNotificationUseCase @Inject constructor(
    private val repository: RuleRepository,
    private val nowProvider: NowProvider = NowProvider { LocalDateTime.now() }
) {
    suspend fun evaluate(packageName: String, appName: String, title: String, text: String): EvaluationResult {
        val rules = repository.getRules().firstOrNull() ?: return EvaluationResult.Ignore
        val now = nowProvider.now()

        var pendingMute: EvaluationResult.Mute? = null
        var isAnyRuleActiveForApp = false

        for (rule in rules) {
            if (!rule.isActive) continue
            val isAnyApp = rule.targetPackage == "ANY" || rule.targetPackage.isEmpty()
            val matchApp = isAnyApp || (
                           packageName.equals(rule.targetPackage, ignoreCase = true) ||
                           appName.equals(rule.targetPackage, ignoreCase = true))

            if (!matchApp) continue

            val isWithinTime = rule.isActiveAt(now)

            if (isWithinTime) {
                isAnyRuleActiveForApp = true // Mark that the app has an active rule right now
                val keywords = com.example.notivib.domain.model.parseKeywords(rule.keyword)
                val matchedKwList = if (keywords.isEmpty()) {
                    emptyList()
                } else {
                    keywords.filter { kw ->
                        title.contains(kw, ignoreCase = true) || text.contains(kw, ignoreCase = true)
                    }
                }

                val matchKeyword = keywords.isEmpty() || matchedKwList.isNotEmpty()
                if (matchKeyword) {
                    val ignored = com.example.notivib.domain.model.parseKeywords(rule.ignoredKeywords)
                    val isIgnored = ignored.any { ik ->
                        title.contains(ik, ignoreCase = true) || text.contains(ik, ignoreCase = true)
                    }
                    if (!isIgnored) {
                        // Known limitation: evaluation stops at the first matching rule.
                        // Callers inspect rule.ringAlarm and rule.protectNotification to decide what actions to trigger.
                        return EvaluationResult.TriggerAlarm(rule, matchedKwList)
                    }
                }
            } else if (rule.muteOutsideSchedule && !isAnyApp) {
                pendingMute = EvaluationResult.Mute(rule)
            }
        }
        
        // If ANY rule for this app is currently inside its active schedule, do not mute normal notifications
        if (isAnyRuleActiveForApp) {
            return EvaluationResult.Ignore
        }
        
        return pendingMute ?: EvaluationResult.Ignore
    }
}
