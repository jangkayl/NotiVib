package com.example.notivib.domain.model

private const val MAX_MINUTE = 1440
private val VALID_DAYS = 1..7

/**
 * Returns a human-readable reason this rule must not be imported or saved from outside input,
 * or null when it is valid. Rules already on disk are never validated on load, so existing
 * rules cannot disappear. 1440 is a valid end minute (end of day).
 */
fun AlarmRule.validationError(): String? {
    if (id.isBlank()) return "id is blank"
    if (startTimeMinute !in 0..MAX_MINUTE) return "start time $startTimeMinute is outside 0-$MAX_MINUTE"
    if (endTimeMinute !in 0..MAX_MINUTE) return "end time $endTimeMinute is outside 0-$MAX_MINUTE"
    if (activeDays.isEmpty()) return "no active days"
    activeDays.firstOrNull { it !in VALID_DAYS }?.let { return "active day $it is outside 1-7" }
    for ((day, window) in customTimeWindows) {
        if (day !in VALID_DAYS) return "custom window day $day is outside 1-7"
        if (window.startTimeMinute !in 0..MAX_MINUTE) {
            return "custom window start ${window.startTimeMinute} (day $day) is outside 0-$MAX_MINUTE"
        }
        if (window.endTimeMinute !in 0..MAX_MINUTE) {
            return "custom window end ${window.endTimeMinute} (day $day) is outside 0-$MAX_MINUTE"
        }
    }
    return null
}
