package com.example.notivib.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

private const val LAST_MINUTE_OF_DAY = 1439

fun AlarmRule.windowFor(day: Int): TimeWindow {
    val custom = if (hasCustomTimeWindows) customTimeWindows[day] else null
    return custom ?: TimeWindow(startTimeMinute, endTimeMinute)
}

private fun TimeWindow.isAllDay(): Boolean =
    startTimeMinute == endTimeMinute || (startTimeMinute == 0 && endTimeMinute >= 1440)

private fun TimeWindow.crossesMidnight(): Boolean =
    !isAllDay() && startTimeMinute > endTimeMinute

/**
 * A window belongs to the day it starts on; an overnight window (start > end) spills into the
 * next day. The end minute is inclusive, and start == end means all day.
 */
fun AlarmRule.isActiveAt(now: LocalDateTime): Boolean {
    val minute = now.hour * 60 + now.minute
    val today = now.dayOfWeek.value
    if (activeDays.contains(today)) {
        val w = windowFor(today)
        val activeToday = when {
            w.isAllDay() -> true
            w.crossesMidnight() -> minute >= w.startTimeMinute
            else -> minute in w.startTimeMinute..w.endTimeMinute
        }
        if (activeToday) return true
    }
    val yesterday = now.minusDays(1).dayOfWeek.value
    if (activeDays.contains(yesterday)) {
        val w = windowFor(yesterday)
        if (w.crossesMidnight() && minute <= w.endTimeMinute) return true
    }
    return false
}

/** Start/end instants of every window beginning from yesterday through [from] + 7 days. */
fun AlarmRule.occurrences(from: LocalDate): List<Pair<LocalDateTime, LocalDateTime>> {
    val result = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
    for (offset in -1..7) {
        val date = from.plusDays(offset.toLong())
        if (!activeDays.contains(date.dayOfWeek.value)) continue
        val w = windowFor(date.dayOfWeek.value)
        val midnight = date.atStartOfDay()
        val (start, end) = when {
            w.isAllDay() -> midnight to midnight.plusMinutes(LAST_MINUTE_OF_DAY.toLong())
            w.crossesMidnight() -> midnight.plusMinutes(w.startTimeMinute.toLong()) to
                midnight.plusDays(1).plusMinutes(w.endTimeMinute.toLong())
            else -> midnight.plusMinutes(w.startTimeMinute.toLong()) to
                midnight.plusMinutes(w.endTimeMinute.coerceAtMost(LAST_MINUTE_OF_DAY).toLong())
        }
        result.add(start to end)
    }
    return result
}

/**
 * Next reminder START and END at or after [now] (minute precision). A boundary that merely
 * joins two back-to-back windows (still active a minute after an END, or already active a
 * minute before a START) is skipped.
 */
fun AlarmRule.nextReminderBoundaries(now: LocalDateTime): Pair<LocalDateTime?, LocalDateTime?> {
    val threshold = now.withSecond(0).withNano(0)
    var nextStart: LocalDateTime? = null
    var nextEnd: LocalDateTime? = null
    for ((start, end) in occurrences(now.toLocalDate())) {
        if (!start.isBefore(threshold) && !isActiveAt(start.minusMinutes(1)) &&
            (nextStart == null || start.isBefore(nextStart))
        ) {
            nextStart = start
        }
        if (!end.isBefore(threshold) && !isActiveAt(end.plusMinutes(1)) &&
            (nextEnd == null || end.isBefore(nextEnd))
        ) {
            nextEnd = end
        }
    }
    return nextStart to nextEnd
}
