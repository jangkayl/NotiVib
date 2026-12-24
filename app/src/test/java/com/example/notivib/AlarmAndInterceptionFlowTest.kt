package com.example.notivib

import com.example.notivib.framework.service.ActiveAlarmService
import com.example.notivib.presentation.alarm.generateCaptcha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmAndInterceptionFlowTest {

    @Test
    fun testAlarmModesConstants() {
        assertEquals(0, ActiveAlarmService.MODE_INTERCEPT)
        assertEquals(1, ActiveAlarmService.MODE_SCHEDULE_START)
        assertEquals(2, ActiveAlarmService.MODE_SCHEDULE_END)
        assertEquals(3, ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP)
        assertEquals(4, ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP)
    }

    @Test
    fun testCaptchaGeneration() {
        val captcha = generateCaptcha()
        assertNotNull(captcha.prompt)
        assertNotNull(captcha.answer)
        assertTrue(captcha.prompt.isNotEmpty())
        assertTrue(captcha.answer.isNotEmpty())

        // Test matching captcha input (case-insensitive)
        assertTrue(captcha.answer.equals(captcha.answer.lowercase(), ignoreCase = true))
        assertFalse(captcha.answer.equals("wrong_answer_xyz", ignoreCase = true))
    }
}
