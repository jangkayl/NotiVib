package com.example.notivib.domain.model

import java.util.UUID

data class TimeWindow(val startTimeMinute: Int, val endTimeMinute: Int)

data class AlarmRule(
    val id: String = UUID.randomUUID().toString(),
    val ruleName: String = "",
    val targetPackage: String,
    val keyword: String,
    val startTimeMinute: Int,
    val endTimeMinute: Int,
    val vibrationOnly: Boolean = false,
    val isActive: Boolean = true,
    val activeDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val hasCustomTimeWindows: Boolean = false,
    val customTimeWindows: Map<Int, TimeWindow> = emptyMap(),
    val muteOutsideSchedule: Boolean = false,
    val remindSchedule: Boolean = false,
    val ignoredKeywords: String = "",
    val ringAlarm: Boolean = true,
    val protectNotification: Boolean = false,
    val matchWholeWord: Boolean = false,
    /** Give up after 10 minutes unanswered. Off: rings until acknowledged. */
    val autoStop: Boolean = false
)

fun parseKeywords(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val delimiter = if (raw.contains("|||")) "|||" else ","
    return raw.split(delimiter).map { it.trim() }.filter { it.isNotEmpty() }
}

/** Inverse of [parseKeywords]. A lone keyword containing a comma gets a trailing delimiter so it is not re-split. */
fun joinKeywords(list: List<String>): String {
    val joined = list.joinToString("|||")
    return if (list.size == 1 && list[0].contains(',')) "$joined|||" else joined
}
