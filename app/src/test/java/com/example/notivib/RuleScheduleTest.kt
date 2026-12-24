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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RuleScheduleTest {

    // 2026-12-21 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int): LocalDateTime =
        LocalDateTime.of(2026, 12, 20 + day, hour, minute).also {
            assertEquals(day, it.dayOfWeek.value)
        }

    private fun rule(
        days: Set<Int>,
        start: Int,
        end: Int,
        windows: Map<Int, TimeWindow> = emptyMap(),
        mute: Boolean = false
    ) = AlarmRule(
        id = "r",
        ruleName = "r",
        targetPackage = "com.app",
        keyword = "",
        startTimeMinute = start,
        endTimeMinute = end,
        activeDays = days,
        hasCustomTimeWindows = windows.isNotEmpty(),
        customTimeWindows = windows,
        muteOutsideSchedule = mute,
        remindSchedule = true
    )

    private val overnight = rule(setOf(1), 22 * 60, 6 * 60)

    @Test
    fun overnightMondayRule_activeAcrossMidnightOnly() {
        assertFalse(overnight.isActiveAt(at(1, 2, 0)))
        assertTrue(overnight.isActiveAt(at(1, 23, 0)))
        assertTrue(overnight.isActiveAt(at(2, 2, 0)))
        assertTrue(overnight.isActiveAt(at(2, 6, 0)))
        assertFalse(overnight.isActiveAt(at(2, 6, 1)))
    }

    private fun evaluate(rule: AlarmRule, now: LocalDateTime): EvaluationResult = runBlocking {
        val repo = FakeRuleRepository(listOf(rule))
        EvaluateNotificationUseCase(repo, NowProvider { now })
            .evaluate("com.app", "App", "title", "text")
    }

    @Test
    fun overnightMondayRule_evaluatorAndMute() {
        val r = overnight.copy(mute = true)
        assertTrue(evaluate(r, at(1, 2, 0)) is EvaluationResult.Mute)
        assertTrue(evaluate(r, at(1, 23, 0)) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(r, at(2, 2, 0)) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(r, at(2, 6, 1)) is EvaluationResult.Mute)
    }

    private fun AlarmRule.copy(mute: Boolean) = copy(muteOutsideSchedule = mute)

    @Test
    fun customWindowsOnAdjacentDays() {
        val r = rule(
            setOf(1, 2), 0, 1439,
            mapOf(1 to TimeWindow(22 * 60, 2 * 60), 2 to TimeWindow(9 * 60, 10 * 60))
        )
        assertTrue(r.isActiveAt(at(2, 1, 0)))   // Monday's spill-over
        assertFalse(r.isActiveAt(at(2, 3, 0)))
        assertFalse(r.isActiveAt(at(2, 8, 59)))
        assertTrue(r.isActiveAt(at(2, 9, 30)))
        assertFalse(r.isActiveAt(at(2, 10, 1)))
        assertFalse(r.isActiveAt(at(3, 1, 0)))  // Tuesday's window does not cross midnight
    }

    @Test
    fun sundayIntoMonday() {
        val r = rule(setOf(7), 23 * 60, 1 * 60)
        assertTrue(r.isActiveAt(at(7, 23, 30)))
        assertTrue(r.isActiveAt(at(1, 0, 30)))
        assertFalse(r.isActiveAt(at(1, 1, 1)))
    }

    @Test
    fun startEqualsEndAndFullRangesAreAllDay() {
        for ((s, e) in listOf(600 to 600, 0 to 1439, 0 to 1440)) {
            val r = rule(setOf(1), s, e)
            assertTrue("$s-$e", r.isActiveAt(at(1, 0, 0)))
            assertTrue("$s-$e", r.isActiveAt(at(1, 23, 59)))
            assertFalse("$s-$e", r.isActiveAt(at(2, 0, 0)))
            assertFalse("$s-$e", r.isActiveAt(at(7, 12, 0)))
        }
    }

    @Test
    fun reopeningDuringOvernightWindowKeepsTonightsEndReminder() {
        val (start, end) = overnight.nextReminderBoundaries(at(2, 2, 0))
        assertEquals(at(2, 6, 0), end)
        assertEquals(at(1, 22, 0).plusDays(7), start)
    }

    @Test
    fun allDayEveryDayHasNoReminders() {
        val r = rule((1..7).toSet(), 0, 1439)
        val (start, end) = r.nextReminderBoundaries(at(3, 12, 0))
        assertNull(start)
        assertNull(end)
    }

    @Test
    fun allDayMondayOnlyHasBothReminders() {
        val r = rule(setOf(1), 0, 1440)
        val (start, end) = r.nextReminderBoundaries(at(3, 12, 0))
        assertEquals(at(1, 0, 0).plusDays(7), start)
        assertEquals(at(1, 23, 59).plusDays(7), end)
        assertNotNull(start)
    }

    @Test
    fun reschedulingGuardSkipsTheMinuteJustFired() {
        val now = at(1, 22, 0)
        val (startNow, _) = overnight.nextReminderBoundaries(now)
        assertEquals(now, startNow)
        val (startNext, _) = overnight.nextReminderBoundaries(now.plusMinutes(1))
        assertEquals(now.plusDays(7), startNext)
    }

}
