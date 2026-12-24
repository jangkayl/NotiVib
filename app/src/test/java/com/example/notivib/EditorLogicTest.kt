package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.presentation.rules_list.EditorTarget
import com.example.notivib.presentation.rules_list.badgeLabel
import com.example.notivib.presentation.rules_list.calculateOutsideScheduleMinutes
import com.example.notivib.presentation.rules_list.clampPickerTime
import com.example.notivib.presentation.rules_list.decodeWindows
import com.example.notivib.presentation.rules_list.droppedNoticeText
import com.example.notivib.presentation.rules_list.editorWindowFor
import com.example.notivib.presentation.rules_list.encodeWindows
import com.example.notivib.presentation.rules_list.formatActiveDays
import com.example.notivib.presentation.rules_list.hasRuleAction
import com.example.notivib.presentation.rules_list.shouldOpenNotificationSettings
import com.example.notivib.presentation.rules_list.shouldWarnRingForEverything
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLogicTest {

    @Test
    fun missingCustomDay_usesGlobalWindowNotAllDay() {
        val custom = mapOf(2 to TimeWindow(60, 120))
        assertEquals(TimeWindow(540, 1020), editorWindowFor(1, custom, 540, 1020))
        assertEquals(TimeWindow(60, 120), editorWindowFor(2, custom, 540, 1020))
    }

    @Test
    fun outsideMinutes_withMissingCustomDays_followsGlobalWindow() {
        // 09:00-17:00 inclusive = 481 active minutes, so 959 outside per day, one active day.
        val minutes = calculateOutsideScheduleMinutes(setOf(1), true, 540, 1020, emptyMap())
        assertEquals(959 + 6 * 1440, minutes)
    }

    @Test
    fun cardDayLabels_areUnambiguous() {
        assertEquals("Tue • Sat • Sun", formatActiveDays(setOf(2, 6, 7)))
        assertEquals("Everyday", formatActiveDays((1..7).toSet()))
        assertEquals("Mon", formatActiveDays(setOf(1)))
    }

    @Test
    fun pickerClampsEndOfDay() {
        assertEquals(23 to 59, clampPickerTime(24, 0))
        assertEquals(9 to 30, clampPickerTime(9, 30))
        assertEquals(23 to 59, clampPickerTime(23, 59))
    }

    @Test
    fun warnsOnlyForAnyAppInterceptAllRing() {
        assertTrue(shouldWarnRingForEverything("ANY", true, true))
        assertFalse(shouldWarnRingForEverything("ANY", true, false))
        assertFalse(shouldWarnRingForEverything("ANY", false, true))
        assertFalse(shouldWarnRingForEverything("com.app", true, true))
    }

    @Test
    fun muteDoesNotCountAsAnActionForAnyApp() {
        assertFalse(hasRuleAction("ANY", ringAlarm = false, protectNotification = false, muteOutsideSchedule = true))
        assertTrue(hasRuleAction("com.app", ringAlarm = false, protectNotification = false, muteOutsideSchedule = true))
        assertTrue(hasRuleAction("ANY", ringAlarm = false, protectNotification = true, muteOutsideSchedule = false))
        assertFalse(hasRuleAction("com.app", false, false, false))
    }

    @Test
    fun badgeCapsAt99() {
        assertEquals("7", badgeLabel(7))
        assertEquals("99", badgeLabel(99))
        assertEquals("99+", badgeLabel(200))
    }

    @Test
    fun permissionSettingsOpenOnlyAfterPermanentDenial() {
        assertTrue(shouldOpenNotificationSettings(granted = false, canShowRationale = false))
        assertFalse(shouldOpenNotificationSettings(granted = false, canShowRationale = true))
        assertFalse(shouldOpenNotificationSettings(granted = true, canShowRationale = false))
    }

    @Test
    fun droppedNotice() {
        assertNull(droppedNoticeText(0))
        assertEquals("1 oldest message was dropped (limit 200)", droppedNoticeText(1))
        assertEquals("5 oldest messages were dropped (limit 200)", droppedNoticeText(5))
    }

    @Test
    fun customWindows_roundTripThroughSavedState() {
        val windows = mapOf(3 to TimeWindow(60, 120), 1 to TimeWindow(0, 1440))
        assertEquals(windows, decodeWindows(encodeWindows(windows)))
        assertEquals(emptyMap<Int, TimeWindow>(), decodeWindows(emptyList()))
    }

    @Test
    fun editorTarget_roundTripsEditPasteAndNew() {
        val rule = AlarmRule(id = "r1", ruleName = "Work", targetPackage = "com.app", keyword = "a|||b",
            startTimeMinute = 60, endTimeMinute = 1440, matchWholeWord = true)
        val edit = EditorTarget.fromJson(EditorTarget(rule, isNew = false).toJson())
        assertEquals(rule, edit?.rule)
        assertFalse(edit!!.isNew)
        val pasted = EditorTarget.fromJson(EditorTarget(rule, isNew = true).toJson())
        assertTrue(pasted!!.isNew)
        assertNotNull(pasted.rule)
        val fresh = EditorTarget.fromJson(EditorTarget(null, isNew = true).toJson())
        assertNull(fresh!!.rule)
        assertTrue(fresh.isNew)
        assertNull(EditorTarget.fromJson("not json"))
    }
}
