package com.example.notivib.domain.manager

import com.example.notivib.domain.model.AlarmRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPolicyTest {

    private fun rule(active: Boolean = true, remind: Boolean = true) = AlarmRule(
        id = "r",
        ruleName = "r",
        targetPackage = "com.app",
        keyword = "",
        startTimeMinute = 0,
        endTimeMinute = 1439,
        isActive = active,
        remindSchedule = remind
    )

    @Test
    fun rings_onlyForExistingActiveRuleWithRemindersWhileEngineOn() {
        assertTrue(shouldRing(rule(), engineOn = true))
        assertFalse(shouldRing(null, engineOn = true))
        assertFalse(shouldRing(rule(active = false), engineOn = true))
        assertFalse(shouldRing(rule(remind = false), engineOn = true))
    }

    @Test
    fun suspendedEngine_keepsReminderSilent() {
        assertFalse(shouldRing(rule(), engineOn = false))
    }

    @Test
    fun rearm_notArmedOrFuture() {
        assertTrue(shouldRearm(null, 1_000_000L))
        assertTrue(shouldRearm(2_000_000L, 1_000_000L))
    }

    @Test
    fun rearm_dueWithinWindowIsLeftAlone() {
        val now = 100 * 60_000L
        assertFalse(shouldRearm(now - 1, now))
        assertFalse(shouldRearm(now - REMINDER_LATE_DELIVERY_MILLIS, now))
    }

    @Test
    fun rearm_dueLongAgoIsRearmed() {
        val now = 100 * 60_000L
        assertTrue(shouldRearm(now - REMINDER_LATE_DELIVERY_MILLIS - 1, now))
    }

    @Test
    fun failedLookup_stillRingsWhileEngineOn_butNeverWhenSuspended() {
        assertTrue(shouldRing(null, engineOn = true, lookupFailed = true))
        assertFalse(shouldRing(null, engineOn = false, lookupFailed = true))
        assertFalse(shouldRing(null, engineOn = true, lookupFailed = false))
    }
}
