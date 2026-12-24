package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.domain.model.isActiveAt
import com.example.notivib.domain.model.nextReminderBoundaries
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.domain.util.NowProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RuleScheduleEdgeTest {

    // 2026-12-21 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int): LocalDateTime =
        LocalDateTime.of(2026, 12, 20 + day, hour, minute).also { assertEquals(day, it.dayOfWeek.value) }

    private fun rule(
        days: Set<Int>,
        start: Int,
        end: Int,
        windows: Map<Int, TimeWindow> = emptyMap(),
        mute: Boolean = false,
        pkg: String = "com.app",
        active: Boolean = true
    ) = AlarmRule(
        targetPackage = pkg, keyword = "", startTimeMinute = start, endTimeMinute = end,
        isActive = active, activeDays = days, hasCustomTimeWindows = windows.isNotEmpty(),
        customTimeWindows = windows, muteOutsideSchedule = mute, remindSchedule = true
    )

    private fun evaluate(now: LocalDateTime, vararg rules: AlarmRule): EvaluationResult = runBlocking {
        EvaluateNotificationUseCase(FakeRuleRepository(rules.toList()), NowProvider { now })
            .evaluate("com.app", "App", "t", "x")
    }

    @Test
    fun customWindowsMissingDayFallsBackToDefault() {
        val r = rule(setOf(1, 2), 9 * 60, 10 * 60, mapOf(1 to TimeWindow(22 * 60, 2 * 60)))
        assertTrue(r.isActiveAt(at(1, 23, 0)))
        assertTrue(r.isActiveAt(at(2, 1, 0)))
        assertFalse(r.isActiveAt(at(2, 2, 1)))
        assertTrue(r.isActiveAt(at(2, 9, 30)))  // Tuesday has no custom window -> default
        assertFalse(r.isActiveAt(at(2, 10, 1)))
        assertFalse(r.isActiveAt(at(3, 1, 0)))
    }

    @Test
    fun customWindowForInactiveDayIsIgnored() {
        val r = rule(setOf(1), 9 * 60, 10 * 60, mapOf(2 to TimeWindow(0, 1439)))
        assertFalse(r.isActiveAt(at(2, 12, 0)))
    }

    @Test
    fun yesterdayInactiveGivesNoSpillover() {
        val r = rule(setOf(2), 22 * 60, 6 * 60)
        assertFalse(r.isActiveAt(at(2, 1, 0)))
        assertTrue(r.isActiveAt(at(2, 23, 0)))
        assertTrue(r.isActiveAt(at(3, 1, 0)))
    }

    @Test
    fun consecutiveOvernightDays() {
        val r = rule(setOf(1, 2), 22 * 60, 6 * 60)
        assertTrue(r.isActiveAt(at(2, 3, 0)))
        assertFalse(r.isActiveAt(at(2, 12, 0)))
        assertTrue(r.isActiveAt(at(2, 23, 0)))
        assertTrue(r.isActiveAt(at(3, 5, 0)))
        assertFalse(r.isActiveAt(at(3, 6, 1)))
        val (start, end) = r.nextReminderBoundaries(at(2, 3, 0))
        assertEquals(at(2, 6, 0), end)
        assertEquals(at(2, 22, 0), start)
    }

    @Test
    fun adjacentWindowsTouchingAtMidnightSuppressJoinReminders() {
        val r = rule(setOf(1, 2), 0, 0, mapOf(1 to TimeWindow(22 * 60, 0), 2 to TimeWindow(0, 6 * 60)))
        assertTrue(r.isActiveAt(at(1, 23, 59)))
        assertTrue(r.isActiveAt(at(2, 0, 0)))
        assertTrue(r.isActiveAt(at(2, 6, 0)))
        assertFalse(r.isActiveAt(at(2, 6, 1)))
        val (start, end) = r.nextReminderBoundaries(at(1, 12, 0))
        assertEquals(at(1, 22, 0), start)
        assertEquals(at(2, 6, 0), end)
    }

    @Test
    fun consecutiveAllDayDaysOnlyRemindAtOuterEdges() {
        val r = rule(setOf(1, 2), 0, 1439)
        val (start, end) = r.nextReminderBoundaries(at(1, 12, 0))
        assertEquals(at(1, 0, 0).plusDays(7), start)
        assertEquals(at(2, 23, 59), end)
    }

    @Test
    fun noActiveDaysMeansNeverActiveNoReminders() {
        val r = rule(emptySet(), 0, 1439)
        assertFalse(r.isActiveAt(at(1, 12, 0)))
        val (s, e) = r.nextReminderBoundaries(at(1, 12, 0))
        assertNull(s)
        assertNull(e)
    }

    @Test
    fun muteWithSeveralRules_activeWindowWinsOverOtherRulesMute() {
        val a = rule(setOf(1), 9 * 60, 10 * 60, mute = true)
        val b = rule(setOf(1), 14 * 60, 15 * 60, mute = true)
        assertTrue(evaluate(at(1, 9, 30), a, b) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(at(1, 14, 30), a, b) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(at(1, 12, 0), a, b) is EvaluationResult.Mute)
    }

    @Test
    fun muteOnlyWhenNoOtherRuleForAppIsActive() {
        val muting = rule(setOf(1), 9 * 60, 10 * 60, mute = true)
        val nonMuting = rule(setOf(1), 14 * 60, 15 * 60)
        assertTrue(evaluate(at(1, 12, 0), nonMuting, muting) is EvaluationResult.Mute)
        // muting rule's own window is outside, but another rule is active -> no mute
        val r = evaluate(at(1, 14, 30), muting, nonMuting)
        assertTrue(r is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun muteWithOvernightRuleAndSecondDayRule() {
        val overnight = rule(setOf(1), 22 * 60, 6 * 60, mute = true)
        val tuesday = rule(setOf(2), 9 * 60, 10 * 60, mute = true)
        assertTrue(evaluate(at(2, 2, 0), overnight, tuesday) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(at(2, 7, 0), overnight, tuesday) is EvaluationResult.Mute)
        assertTrue(evaluate(at(2, 9, 30), overnight, tuesday) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(at(1, 2, 0), overnight, tuesday) is EvaluationResult.Mute)
    }

    @Test
    fun anyPackageAndInactiveRulesNeverMute() {
        val any = rule(setOf(1), 9 * 60, 10 * 60, mute = true, pkg = "ANY")
        val off = rule(setOf(1), 9 * 60, 10 * 60, mute = true, active = false)
        assertTrue(evaluate(at(1, 12, 0), any) is EvaluationResult.Ignore)
        assertTrue(evaluate(at(1, 12, 0), off) is EvaluationResult.Ignore)
    }

    @Test
    fun muteOnNonActiveDay() {
        val r = rule(setOf(1), 9 * 60, 10 * 60, mute = true)
        assertTrue(evaluate(at(3, 9, 30), r) is EvaluationResult.Mute)
    }
}
