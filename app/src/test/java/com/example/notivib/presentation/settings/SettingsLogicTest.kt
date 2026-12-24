package com.example.notivib.presentation.settings

import com.example.notivib.domain.model.AlarmRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLogicTest {

    @Test
    fun fullScreenCard_onlyFromAndroid14WhenNotAllowed() {
        assertTrue(shouldShowFullScreenIntentCard(34, false))
        assertTrue(shouldShowFullScreenIntentCard(35, false))
        assertFalse(shouldShowFullScreenIntentCard(34, true))
        assertFalse(shouldShowFullScreenIntentCard(33, false))
    }

    @Test
    fun importSummary_listsNewAndReplaced() {
        assertEquals("2 new • 1 replaced", importSummary(2, 1))
        assertEquals("3 new", importSummary(3, 0))
        assertEquals("4 replaced", importSummary(0, 4))
        assertEquals("no rules", importSummary(0, 0))
    }

    @Test
    fun mutingLabels_fallBackToTargetAndCap() {
        fun rule(name: String, pkg: String = "com.app") =
            AlarmRule(ruleName = name, targetPackage = pkg, keyword = "", startTimeMinute = 0, endTimeMinute = 1439)
        assertEquals(listOf("Work", "com.chat"), mutingRuleLabels(listOf(rule("Work"), rule("", "com.chat"))))
        val many = (1..7).map { rule("R$it") }
        assertEquals(listOf("R1", "R2", "R3", "R4", "R5", "+2 more"), mutingRuleLabels(many))
    }
}
