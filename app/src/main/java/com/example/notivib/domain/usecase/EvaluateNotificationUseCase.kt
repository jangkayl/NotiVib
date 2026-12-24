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

/** [segment] is the index of the first message the rule matched. */
data class RuleMatch(val rule: AlarmRule, val matchedKeywords: List<String> = emptyList(), val segment: Int = 0)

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

        /** One ringing rule that must be acknowledged keeps the alarm going. */
        val autoStop: Boolean get() = matches.filter { it.rule.ringAlarm }.all { it.rule.autoStop }
        val protectRule: AlarmRule? get() = matches.firstOrNull { it.rule.protectNotification }?.rule

        /** The rule to name in history: the ringing one, else the first match. */
        val loggedRule: AlarmRule get() = ringRule ?: rule
    }
    data class Mute(val rule: AlarmRule) : EvaluationResult()
    object Ignore : EvaluationResult()
}

class EvaluateNotificationUseCase @Inject constructor(
    private val repository: RuleRepository,
    private val nowProvider: NowProvider = NowProvider { LocalDateTime.now() }
) {
    /**
     * [isNoise] marks status notifications (ongoing, progress, media, grouped summaries): intercept-all
     * rules skip them, keyword rules still match, and they are never muted.
     *
     * [segments] holds one text per new message. A rule's keywords and ignored keywords are checked within
     * one message at a time, so an ignored word in one message cannot silence another.
     */
    suspend fun evaluate(
        packageName: String,
        appName: String,
        title: String,
        text: String,
        isNoise: Boolean = false,
        segments: List<String> = listOf(text)
    ): EvaluationResult {
        val rules = repository.getRules().firstOrNull() ?: return EvaluationResult.Ignore
        val now = nowProvider.now()
        val normTitle = normalizeForMatch(title)
        val normSegments = segments.map { normalizeForMatch(it) }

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
                if (isNoise && keywords.isEmpty()) continue
                val ignored = parseKeywords(rule.ignoredKeywords).map { normalizeForMatch(it) }
                fun has(haystack: String, keyword: String) = containsKeyword(haystack, keyword, rule.matchWholeWord)

                val matchedKeywords = LinkedHashSet<String>()
                var firstSegment = -1
                if (ignored.none { has(normTitle, it) }) {
                    normSegments.forEachIndexed { index, segment ->
                        if (ignored.any { has(segment, it) }) return@forEachIndexed
                        val found = keywords.filter { kw ->
                            val nk = normalizeForMatch(kw)
                            has(normTitle, nk) || has(segment, nk)
                        }
                        if (keywords.isEmpty() || found.isNotEmpty()) {
                            if (firstSegment < 0) firstSegment = index
                            matchedKeywords.addAll(found)
                        }
                    }
                }
                if (firstSegment >= 0) {
                    matches.add(RuleMatch(rule, keywords.filter { it in matchedKeywords }, firstSegment))
                }
            } else if (rule.muteOutsideSchedule && !isAnyApp) {
                pendingMute = EvaluationResult.Mute(rule)
            }
        }

        if (matches.isNotEmpty()) return EvaluationResult.TriggerAlarm(matches)
        if (isAppRuleActive) return EvaluationResult.Ignore
        return if (isNoise) EvaluationResult.Ignore else pendingMute ?: EvaluationResult.Ignore
    }
}
