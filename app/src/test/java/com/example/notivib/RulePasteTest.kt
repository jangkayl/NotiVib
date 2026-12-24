package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import com.example.notivib.domain.model.parsePastedRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulePasteTest {

    private val rule = AlarmRule(
        id = "original", ruleName = "Work", targetPackage = "com.app", keyword = "urgent|||ok",
        startTimeMinute = 540, endTimeMinute = 1020, activeDays = setOf(2, 6, 7), matchWholeWord = true
    )

    @Test
    fun copiedRule_pastesAsNewRuleWithFreshId() {
        val text = RuleSerialization.serializeRule(rule).toString(4)
        val pasted = parsePastedRule(text) { "fresh" }.getOrThrow()
        assertEquals(rule.copy(id = "fresh"), pasted)
    }

    @Test
    fun legacyCopyWithoutId_stillPastes() {
        val obj = RuleSerialization.serializeRule(rule).apply { remove("id") }
        val pasted = parsePastedRule(obj.toString()) { "fresh" }.getOrThrow()
        assertEquals("fresh", pasted.id)
        assertEquals("Work", pasted.ruleName)
    }

    @Test
    fun invalidContent_isRejectedWithReason() {
        val bad = RuleSerialization.serializeRule(rule.copy(startTimeMinute = 2000)).toString()
        val error = parsePastedRule(bad).exceptionOrNull()
        assertTrue(error?.message?.contains("start time") == true)
        assertTrue(parsePastedRule("hello").isFailure)
        val noDays = RuleSerialization.serializeRule(rule.copy(activeDays = emptySet())).toString()
        assertTrue(parsePastedRule(noDays).isFailure)
    }

    @Test
    fun eachPasteGetsDifferentId() {
        val text = RuleSerialization.serializeRule(rule).toString()
        assertNotEquals(parsePastedRule(text).getOrThrow().id, parsePastedRule(text).getOrThrow().id)
    }
}
