package com.example.notivib.framework.utils

import com.example.notivib.framework.service.ActiveAlarmService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AlarmStateTest {

    private val entry = AlarmEntry("Slack", "urgent", "Rule", "r1", ActiveAlarmService.MODE_INTERCEPT)

    @Before
    fun reset() {
        AlarmState.clear()
    }

    @Test
    fun startDecision() {
        assertEquals(StartAction.START_NEW, decideStart(false, ActiveAlarmService.MODE_INTERCEPT))
        assertEquals(StartAction.START_NEW, decideStart(false, ActiveAlarmService.MODE_SCHEDULE_START))
        assertEquals(StartAction.APPEND, decideStart(true, ActiveAlarmService.MODE_INTERCEPT))
        for (mode in 1..4) assertEquals(StartAction.RETRY_REMINDER, decideStart(true, mode))
    }

    @Test
    fun modeHelpers() {
        assertTrue(isFollowUpMode(ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP))
        assertTrue(isFollowUpMode(ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP))
        assertFalse(isFollowUpMode(ActiveAlarmService.MODE_SCHEDULE_START))
        assertFalse(isFollowUpMode(ActiveAlarmService.MODE_INTERCEPT))
        assertTrue(schedulesFollowUp(ActiveAlarmService.MODE_SCHEDULE_START))
        assertTrue(schedulesFollowUp(ActiveAlarmService.MODE_SCHEDULE_END))
        assertFalse(schedulesFollowUp(ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP))
        assertFalse(schedulesFollowUp(ActiveAlarmService.MODE_INTERCEPT))
        assertTrue(isScheduleStartMode(ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP))
        assertFalse(isScheduleStartMode(ActiveAlarmService.MODE_SCHEDULE_END))
    }

    @Test
    fun stateLifecycleAndMoreCount() {
        assertFalse(AlarmState.isRunning)
        AlarmState.begin(entry, vibrationOnly = true, now = 1000L)
        assertTrue(AlarmState.isRunning)
        AlarmState.addMore(vibrationOnly = true)
        AlarmState.addMore(vibrationOnly = false)
        val snap = AlarmState.snapshot.value!!
        assertEquals(2, snap.moreCount)
        assertFalse(snap.vibrationOnly)
        assertEquals(entry, AlarmState.clear()!!.primary)
        assertNull(AlarmState.snapshot.value)
        assertNull(AlarmState.clear())
    }

    @Test
    fun addMoreWithoutAlarmDoesNothing() {
        AlarmState.addMore(false)
        assertNull(AlarmState.snapshot.value)
    }

    @Test
    fun alarmScreenClosesWhenNothingRingingOrExpired() {
        assertTrue(shouldCloseAlarmScreen(null, 5L))
        AlarmState.begin(entry, false, now = 1000L, autoStop = true)
        val snap = AlarmState.snapshot.value!!
        assertFalse(shouldCloseAlarmScreen(snap, 1000L))
        assertFalse(shouldCloseAlarmScreen(snap, 1000L + ALARM_AUTO_STOP_MILLIS - 1))
        assertTrue(shouldCloseAlarmScreen(snap, 1000L + ALARM_AUTO_STOP_MILLIS))
        assertEquals(ALARM_AUTO_STOP_MILLIS, alarmScreenRemainingMillis(snap, 1000L))
        assertEquals(0L, alarmScreenRemainingMillis(snap, 1000L + ALARM_AUTO_STOP_MILLIS + 5))
    }

    @Test
    fun screenClosedAfterAcknowledgeEvenForLateLaunch() {
        AlarmState.begin(entry, false, now = 1000L)
        AlarmState.clear()
        assertTrue(shouldCloseAlarmScreen(AlarmState.snapshot.value, 1001L))
    }

    @Test
    fun alarmWithoutAutoStopNeverExpires() {
        AlarmState.begin(entry, false, now = 1000L)
        val snap = AlarmState.snapshot.value!!
        assertFalse(shouldCloseAlarmScreen(snap, 1000L + 24 * 60 * 60_000L))
    }

    @Test
    fun aLaterMatchThatMustBeAcknowledgedCancelsAutoStop() {
        AlarmState.begin(entry, false, now = 1000L, autoStop = true)
        AlarmState.addMore(false, autoStop = false)
        assertFalse(AlarmState.snapshot.value!!.autoStop)
        AlarmState.addMore(false, autoStop = true)
        assertFalse(AlarmState.snapshot.value!!.autoStop)
    }

    @Test
    fun autoStopIsTenMinutes() {
        assertEquals(600_000L, ALARM_AUTO_STOP_MILLIS)
    }

    @Test
    fun toneUpgradeOnlyFromSilentToAudible() {
        assertTrue(shouldUpgradeToTone(currentVibrationOnly = true, newVibrationOnly = false))
        assertFalse(shouldUpgradeToTone(true, true))
        assertFalse(shouldUpgradeToTone(false, false))
        assertFalse(shouldUpgradeToTone(false, true))
    }

    @Test
    fun outputPlan() {
        assertEquals(AlarmOutput(true, null), planAlarmOutput(false, false, true, true))
        assertEquals(AlarmOutput(false, null), planAlarmOutput(true, false, true, true))
        assertFalse(planAlarmOutput(false, true, true, true).playTone)
        assertNotNull(planAlarmOutput(false, true, true, true).warning)
        assertFalse(planAlarmOutput(false, false, false, true).playTone)
        assertNotNull(planAlarmOutput(false, false, false, true).warning)
        assertFalse(planAlarmOutput(false, false, true, false).playTone)
        assertNotNull(planAlarmOutput(false, false, true, false).warning)
    }

    @Test
    fun callAudioModesAndManualLoop() {
        assertTrue(isCallAudioMode(2))
        assertTrue(isCallAudioMode(3))
        assertFalse(isCallAudioMode(0))
        assertFalse(isCallAudioMode(1))
        assertTrue(needsManualLoop(27))
        assertFalse(needsManualLoop(28))
    }

    @Test
    fun notificationText() {
        assertEquals("NotiVib alarm", alarmTitle(ActiveAlarmService.MODE_INTERCEPT))
        assertEquals("Confirm the schedule end", alarmTitle(ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP))
        assertEquals("Matched in Slack: a, b", alarmText(entry.copy(keyword = "a|||b"), 0))
        assertEquals("Matched in Slack: urgent · +2 more", alarmText(entry, 2))
        assertEquals(
            "Stopped watching Slack" + (if (entry.ruleName.isNotBlank()) " for ${entry.ruleName}." else "."),
            alarmText(entry.copy(mode = ActiveAlarmService.MODE_SCHEDULE_END), 0)
        )
    }
}
