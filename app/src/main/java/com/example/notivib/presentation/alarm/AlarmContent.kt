package com.example.notivib.presentation.alarm

import com.example.notivib.framework.service.ActiveAlarmService
import com.example.notivib.framework.utils.AlarmEntry

fun formatMinute(minute: Int): String {
    val clamped = minute.coerceIn(0, 1440)
    val h = (clamped / 60) % 24
    val m = clamped % 60
    return "%02d:%02d".format(h, m)
}

data class AlarmUiData(
    val mode: Int,
    val appLabel: String,
    val packageName: String,
    val ruleName: String,
    val keyword: String,
    val messageText: String,
    val messageSender: String,
    val boundaryMinute: Int?,
    val endMinute: Int?,
    val ruleKeywords: String,
    val moreCount: Int,
    val captchaKey: Long
) {
    companion object {
        fun fromEntry(
            entry: AlarmEntry,
            resolvedAppLabel: String,
            moreCount: Int,
            captchaKey: Long
        ): AlarmUiData = AlarmUiData(
            mode = entry.mode,
            appLabel = resolvedAppLabel,
            packageName = entry.packageName,
            ruleName = entry.ruleName,
            keyword = entry.keyword,
            messageText = entry.messageText,
            messageSender = entry.messageSender,
            boundaryMinute = entry.boundaryMinute,
            endMinute = entry.endMinute,
            ruleKeywords = entry.ruleKeywords,
            moreCount = moreCount,
            captchaKey = captchaKey
        )
    }
}

data class AlarmCopy(
    val buddyTitle: String,
    val bigFaceTitle: String,
    val subtitle: String,
    val cardText: String,
    val senderLine: String,
    val chips: List<String>,
    val buttonLabel: String,
    val isFollowUp: Boolean
)

fun splitAlarmKeywords(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val delim = if (raw.contains("|||")) "|||" else ","
    return raw.split(delim).map { it.trim() }.filter { it.isNotEmpty() }
}

fun buildAlarmCopy(data: AlarmUiData): AlarmCopy {
    val appDisplay = data.appLabel.ifBlank { "All apps" }
    val ruleDisplay = data.ruleName.ifBlank { "Rule" }

    return when (data.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START -> {
            val endStr = data.endMinute?.let { formatMinute(it) }
            val kwStr = data.ruleKeywords.trim()
            val cardText = when {
                endStr != null && kwStr.isNotEmpty() -> "Watching until $endStr for $kwStr."
                endStr != null -> "Watching until $endStr."
                kwStr.isNotEmpty() -> "Interception is now on for $kwStr."
                else -> "Interception is now on."
            }
            AlarmCopy(
                buddyTitle = "ON DUTY",
                bigFaceTitle = "On duty",
                subtitle = "Your watch window just opened",
                cardText = cardText,
                senderLine = "Rule: $ruleDisplay",
                chips = emptyList(),
                buttonLabel = "Got it",
                isFollowUp = false
            )
        }
        ActiveAlarmService.MODE_SCHEDULE_END -> {
            val boundaryStr = data.boundaryMinute?.let { formatMinute(it) }
            val cardText = if (boundaryStr != null) {
                "Window closed at $boundaryStr."
            } else {
                "Interception has ended."
            }
            AlarmCopy(
                buddyTitle = "OFF DUTY",
                bigFaceTitle = "Off duty",
                subtitle = "Your watch window just closed",
                cardText = cardText,
                senderLine = "Rule: $ruleDisplay",
                chips = emptyList(),
                buttonLabel = "Got it",
                isFollowUp = false
            )
        }
        ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP -> {
            AlarmCopy(
                buddyTitle = "STILL THERE?",
                bigFaceTitle = "Still there?",
                subtitle = "Your shift started and you have not confirmed",
                cardText = "Prove you are awake",
                senderLine = "Rule: $ruleDisplay",
                chips = emptyList(),
                buttonLabel = "Acknowledge",
                isFollowUp = true
            )
        }
        ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> {
            AlarmCopy(
                buddyTitle = "WRAPPED UP?",
                bigFaceTitle = "Wrapped up?",
                subtitle = "Confirm the window has ended",
                cardText = "Prove you are awake",
                senderLine = "Rule: $ruleDisplay",
                chips = emptyList(),
                buttonLabel = "Acknowledge",
                isFollowUp = true
            )
        }
        else -> {
            val body = data.messageText.trim().ifEmpty { "Open $appDisplay to read it." }
            val sender = data.messageSender.trim().ifEmpty { appDisplay }
            AlarmCopy(
                buddyTitle = "URGENT",
                bigFaceTitle = body,
                subtitle = "Rule: $ruleDisplay",
                cardText = body,
                senderLine = sender,
                chips = splitAlarmKeywords(data.keyword),
                buttonLabel = "Got it",
                isFollowUp = false
            )
        }
    }
}
