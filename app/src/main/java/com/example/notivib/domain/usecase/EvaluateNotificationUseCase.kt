package com.example.notivib.domain.usecase

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.repository.RuleRepository
import kotlinx.coroutines.flow.firstOrNull
import com.example.notivib.domain.model.isActiveAt
import com.example.notivib.domain.model.parseKeywords
import com.example.notivib.domain.util.NowProvider
import com.example.notivib.domain.util.containsKeyword
import com.example.notivib.domain.util.normalizeForMatch
import java.time.LocalDateTime
import javax.inject.Inject

data class RuleMatch(val rule: AlarmRule, val matchedKeywords: List<String> = emptyList())

sealed class EvaluationResult {
    /** [matches] is never empty and keeps rule order. Callers act on [ringMatch] and [protectRule]. */
    data class TriggerAlarm(val matches: List<RuleMatch>) : EvaluationResult() {
        val rule: AlarmRule get() = matches.first().rule
        val matchedKeywords: List<String> get() = matches.first().matchedKeywords

        /** An audible rule beats a vibration-only one. */
        val ringMatch: RuleMatch?
            get() {
                val ringing = matches.filter { it.rule.ringAlarm }
                return ringing.firstOrNull { !it.rule.vibrationOnly } ?: ringing.firstOrNull()
            }
        val ringRule: AlarmRule? get() = ringMatch?.rule
        val protectRule: AlarmRule? get() = matches.firstOrNull { it.rule.protectNotification }?.rule
    }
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
        val normTitle = normalizeForMatch(title)
        val normText = normalizeForMatch(text)

        val matches = mutableListOf<RuleMatch>()
        var pendingMute: EvaluationResult.Mute? = null
        var isAppRuleActive = false

        for (rule in rules) {
            if (!rule.isActive) continue
            val isAnyApp = rule.targetPackage == "ANY" || rule.targetPackage.isEmpty()
            val matchApp = isAnyApp || (
                           packageName.equals(rule.targetPackage, ignoreCase = true) ||
                           appName.equals(rule.targetPackage, ignoreCase = true))

            if (!matchApp) continue

            if (rule.isActiveAt(now)) {
                // Only an app-specific rule in its window suppresses muting; an "Any app" rule must not
                // disable muting for every app.
                if (!isAnyApp) isAppRuleActive = true
                val keywords = parseKeywords(rule.keyword)
                val matchedKwList = keywords.filter { kw ->
                    val nk = normalizeForMatch(kw)
                    containsKeyword(normTitle, nk, rule.matchWholeWord) || containsKeyword(normText, nk, rule.matchWholeWord)
                }

                if (keywords.isEmpty() || matchedKwList.isNotEmpty()) {
                    val isIgnored = parseKeywords(rule.ignoredKeywords).any { ik ->
                        val ni = normalizeForMatch(ik)
                        containsKeyword(normTitle, ni, rule.matchWholeWord) || containsKeyword(normText, ni, rule.matchWholeWord)
                    }
                    if (!isIgnored) matches.add(RuleMatch(rule, matchedKwList))
                }
            } else if (rule.muteOutsideSchedule && !isAnyApp) {
                pendingMute = EvaluationResult.Mute(rule)
            }
        }

        if (matches.isNotEmpty()) return EvaluationResult.TriggerAlarm(matches)
        if (isAppRuleActive) return EvaluationResult.Ignore
        return pendingMute ?: EvaluationResult.Ignore
    }
}
