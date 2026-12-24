package com.example.notivib

import com.example.notivib.data.local.parseRulesOrBackup
import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.domain.model.validationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleImportLegacyTest {
    @Test fun legacyRule_emptyPackageAndKeyword_roundTripsAndValidates() {
        val legacy = AlarmRule(
            id = "L", targetPackage = "", keyword = "", startTimeMinute = 0, endTimeMinute = 1440,
            customTimeWindows = mapOf(7 to TimeWindow(0, 1440)), hasCustomTimeWindows = true
        )
        val parsed = RuleSerialization.parseRules(RuleSerialization.serializeRules(listOf(legacy)))
        assertEquals(listOf(legacy), parsed)
        assertNull(parsed[0].validationError())
    }

    @Test fun oldExportMissingOptionalFields_parsesAndValidates() {
        val json = """[{"id":"x","targetPackage":"ANY","keyword":"k","startTimeMinute":60,"endTimeMinute":120}]"""
        val r = RuleSerialization.parseRules(json).single()
        assertNull(r.validationError())
        assertEquals(setOf(1, 2, 3, 4, 5, 6, 7), r.activeDays)
    }

    @Test fun validJsonButWrongShape_isBackedUpNotLost() {
        var saved: String? = null
        val raw = """[{"id":"x"}]"""
        assertTrue(parseRulesOrBackup(raw) { saved = it }.isEmpty())
        assertEquals(raw, saved)
    }
}
