package com.example.notivib.presentation.alarm

import com.example.notivib.framework.service.ActiveAlarmService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmContentTest {

    private fun baseData(mode: Int) = AlarmUiData(
        mode = mode,
        appLabel = "Slack",
        packageName = "com.slack",
        ruleName = "On-call pages",
        keyword = "sev1|||outage",
        messageText = "sev1: checkout is returning 500s",
        messageSender = "#incidents · Dana",
        boundaryMinute = 1080,
        endMinute = 1080,
        ruleKeywords = "sev1, outage",
        moreCount = 0,
        captchaKey = 1L
    )

    @Test
    fun formatMinute_formatsHhMmAndClamps() {
        assertEquals("00:00", formatMinute(0))
        assertEquals("09:05", formatMinute(9 * 60 + 5))
        assertEquals("18:00", formatMinute(18 * 60))
        assertEquals("00:00", formatMinute(1440))
    }

    @Test
    fun intercept_withBodyAndKeywords() {
        val copy = buildAlarmCopy(baseData(ActiveAlarmService.MODE_INTERCEPT))
        assertEquals("URGENT", copy.buddyTitle)
        assertEquals("Rule: On-call pages", copy.subtitle)
        assertEquals("sev1: checkout is returning 500s", copy.cardText)
        assertEquals("#incidents · Dana", copy.senderLine)
        assertEquals(listOf("sev1", "outage"), copy.chips)
        assertEquals("Got it", copy.buttonLabel)
        assertFalse(copy.isFollowUp)
    }

    @Test
    fun intercept_withoutBody_fallsBackToOpenApp() {
        val copy = buildAlarmCopy(
            baseData(ActiveAlarmService.MODE_INTERCEPT).copy(messageText = "", messageSender = "")
        )
        assertEquals("Open Slack to read it.", copy.cardText)
        assertEquals("Slack", copy.senderLine)
    }

    @Test
    fun scheduleStart_allVariants() {
        val full = buildAlarmCopy(baseData(ActiveAlarmService.MODE_SCHEDULE_START))
        assertEquals("ON DUTY", full.buddyTitle)
        assertEquals("On duty", full.bigFaceTitle)
        assertEquals("Your watch window just opened", full.subtitle)
        assertEquals("Watching until 18:00 for sev1, outage.", full.cardText)
        assertEquals("Got it", full.buttonLabel)

        val noKw = buildAlarmCopy(baseData(ActiveAlarmService.MODE_SCHEDULE_START).copy(ruleKeywords = ""))
        assertEquals("Watching until 18:00.", noKw.cardText)

        val noEnd = buildAlarmCopy(baseData(ActiveAlarmService.MODE_SCHEDULE_START).copy(endMinute = null))
        assertEquals("Interception is now on for sev1, outage.", noEnd.cardText)

        val neither = buildAlarmCopy(
            baseData(ActiveAlarmService.MODE_SCHEDULE_START).copy(endMinute = null, ruleKeywords = "")
        )
        assertEquals("Interception is now on.", neither.cardText)
    }

    @Test
    fun scheduleEnd_withAndWithoutBoundary() {
        val withBoundary = buildAlarmCopy(baseData(ActiveAlarmService.MODE_SCHEDULE_END))
        assertEquals("OFF DUTY", withBoundary.buddyTitle)
        assertEquals("Off duty", withBoundary.bigFaceTitle)
        assertEquals("Your watch window just closed", withBoundary.subtitle)
        assertEquals("Window closed at 18:00.", withBoundary.cardText)

        val withoutBoundary = buildAlarmCopy(
            baseData(ActiveAlarmService.MODE_SCHEDULE_END).copy(boundaryMinute = null)
        )
        assertEquals("Interception has ended.", withoutBoundary.cardText)
    }

    @Test
    fun followUps_copyAndButton() {
        val startFu = buildAlarmCopy(baseData(ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP))
        assertEquals("STILL THERE?", startFu.buddyTitle)
        assertEquals("Still there?", startFu.bigFaceTitle)
        assertEquals("Your shift started and you have not confirmed", startFu.subtitle)
        assertEquals("Prove you are awake", startFu.cardText)
        assertEquals("Acknowledge", startFu.buttonLabel)
        assertTrue(startFu.isFollowUp)

        val endFu = buildAlarmCopy(baseData(ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP))
        assertEquals("WRAPPED UP?", endFu.buddyTitle)
        assertEquals("Wrapped up?", endFu.bigFaceTitle)
        assertEquals("Confirm the window has ended", endFu.subtitle)
        assertEquals("Prove you are awake", endFu.cardText)
        assertEquals("Acknowledge", endFu.buttonLabel)
        assertTrue(endFu.isFollowUp)
    }
}
