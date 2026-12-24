package com.example.notivib.presentation.rules_list

import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.domain.repository.MAX_PROTECTED_NOTICES

/**
 * The window a day uses when it has no custom entry: the global window, exactly what the
 * engine falls back to, so the editor shows what will actually happen.
 */
fun editorWindowFor(
    day: Int,
    customTimeWindows: Map<Int, TimeWindow>,
    globalStartMinute: Int,
    globalEndMinute: Int
): TimeWindow = customTimeWindows[day] ?: TimeWindow(globalStartMinute, globalEndMinute)

val EDITOR_DAY_LABELS = listOf(1 to "Mo", 2 to "Tu", 3 to "We", 4 to "Th", 5 to "Fr", 6 to "Sa", 7 to "Su")

private val CARD_DAY_LABELS = mapOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")

fun formatActiveDays(days: Set<Int>): String =
    if (days.size == 7) "Everyday" else days.sorted().joinToString(" • ") { CARD_DAY_LABELS[it] ?: "" }

/** End minute 1440 means end of day, which the time picker cannot show; it tops out at 23:59. */
fun clampPickerTime(hour: Int, minute: Int): Pair<Int, Int> =
    if (hour >= 24) 23 to 59 else hour to minute

/** Any app + intercept-all + ring alarm rings for every notification on the phone. */
fun shouldWarnRingForEverything(targetPackage: String, interceptAll: Boolean, ringAlarm: Boolean): Boolean =
    targetPackage == "ANY" && interceptAll && ringAlarm

/** Muting never applies to Any-app rules, so it does not count as an action for them. */
fun hasRuleAction(targetPackage: String, ringAlarm: Boolean, protectNotification: Boolean, muteOutsideSchedule: Boolean): Boolean =
    ringAlarm || protectNotification || (muteOutsideSchedule && targetPackage != "ANY")

fun badgeLabel(count: Int): String = if (count > 99) "99+" else count.toString()

/** After a second denial the system stops showing the permission dialog, so send the user to settings. */
fun shouldOpenNotificationSettings(granted: Boolean, canShowRationale: Boolean): Boolean =
    !granted && !canShowRationale

fun droppedNoticeText(dropped: Int): String? = when {
    dropped <= 0 -> null
    dropped == 1 -> "1 oldest message was dropped (limit $MAX_PROTECTED_NOTICES)"
    else -> "$dropped oldest messages were dropped (limit $MAX_PROTECTED_NOTICES)"
}

fun encodeWindows(windows: Map<Int, TimeWindow>): List<Int> =
    windows.toSortedMap().flatMap { (day, w) -> listOf(day, w.startTimeMinute, w.endTimeMinute) }

fun decodeWindows(flat: List<Int>): Map<Int, TimeWindow> =
    flat.chunked(3).filter { it.size == 3 }.associate { (day, start, end) -> day to TimeWindow(start, end) }
