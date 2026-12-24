package com.example.notivib.domain.manager

import com.example.notivib.domain.model.AlarmRule

/** A reminder that was due this recently and has not fired may still be delivered late (Doze, inexact alarms). */
const val REMINDER_LATE_DELIVERY_MILLIS = 10 * 60_000L

/** If the rule could not be read at all ([lookupFailed]) the reminder still rings from the intent's data while the engine is on. A reminder (or its follow-up) rings only for a rule that still exists, is active and wants reminders; D9: never while the engine is suspended. */
fun shouldRing(rule: AlarmRule?, engineOn: Boolean, lookupFailed: Boolean = false): Boolean =
    engineOn && if (lookupFailed) true else rule != null && rule.isActive && rule.remindSchedule

/**
 * Whether the sweep should re-arm a reminder whose last expected time is [expectedMillis] (null = not armed).
 * One that came due within the late-delivery window and has not fired is left alone so the sweep cannot
 * replace the pending alarm with the next occurrence and lose it.
 */
fun shouldRearm(expectedMillis: Long?, nowMillis: Long): Boolean =
    expectedMillis == null || expectedMillis > nowMillis || nowMillis - expectedMillis > REMINDER_LATE_DELIVERY_MILLIS
