package com.example.notivib.presentation.settings

import com.example.notivib.domain.model.AlarmRule

private const val FULL_SCREEN_INTENT_PERMISSION_SDK = 34
private const val MAX_LISTED_RULES = 5

/** From Android 14 the full-screen alarm needs a user-granted setting; before that it is automatic. */
fun shouldShowFullScreenIntentCard(sdkInt: Int, canUseFullScreenIntent: Boolean): Boolean =
    sdkInt >= FULL_SCREEN_INTENT_PERMISSION_SDK && !canUseFullScreenIntent

fun importSummary(newCount: Int, replacedCount: Int): String = buildList {
    if (newCount > 0) add("$newCount new")
    if (replacedCount > 0) add("$replacedCount replaced")
}.ifEmpty { listOf("no rules") }.joinToString(" • ")

/** Short, readable names for the rules that dismiss notifications, capped so the dialog stays small. */
fun mutingRuleLabels(rules: List<AlarmRule>): List<String> {
    val names = rules.map { it.ruleName.ifBlank { if (it.targetPackage == "ANY") "All applications" else it.targetPackage } }
    return if (names.size <= MAX_LISTED_RULES) names
    else names.take(MAX_LISTED_RULES) + "+${names.size - MAX_LISTED_RULES} more"
}
