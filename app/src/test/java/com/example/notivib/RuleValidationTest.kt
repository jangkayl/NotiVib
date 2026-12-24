package com.example.notivib

import com.example.notivib.data.local.parseRulesOrBackup
import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.domain.model.validationError
import com.example.notivib.domain.repository.RuleRepository
import com.example.notivib.domain.usecase.ImportRulesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleValidationTest {

    private fun rule(id: String = "r1", block: AlarmRule.() -> AlarmRule = { this }) =
        AlarmRule(id = id, targetPackage = "ANY", keyword = "x", startTimeMinute = 0, endTimeMinute = 1440).block()

    @Test fun validRule_hasNoError() = assertNull(rule().validationError())

    @Test fun endMinute1440_isAccepted() = assertNull(rule { copy(endTimeMinute = 1440) }.validationError())

    @Test fun blankId_rejected() = assertNotNull(rule(id = " ").validationError())

    @Test fun startOutOfRange_rejected() {
        assertNotNull(rule { copy(startTimeMinute = -1) }.validationError())
        assertNotNull(rule { copy(startTimeMinute = 1441) }.validationError())
    }

    @Test fun endOutOfRange_rejected() {
        assertNotNull(rule { copy(endTimeMinute = -1) }.validationError())
        assertNotNull(rule { copy(endTimeMinute = 1441) }.validationError())
    }

    @Test fun emptyDaysWithMute_rejected() =
        assertNotNull(rule { copy(activeDays = emptySet(), muteOutsideSchedule = true) }.validationError())

    @Test fun dayOutOfRange_rejected() {
        assertNotNull(rule { copy(activeDays = setOf(0)) }.validationError())
        assertNotNull(rule { copy(activeDays = setOf(1, 8)) }.validationError())
    }

    @Test fun customWindowKeyOutOfRange_rejected() =
        assertNotNull(rule { copy(customTimeWindows = mapOf(8 to TimeWindow(0, 60))) }.validationError())

    @Test fun customWindowMinutesOutOfRange_rejected() {
        assertNotNull(rule { copy(customTimeWindows = mapOf(1 to TimeWindow(-5, 60))) }.validationError())
        assertNotNull(rule { copy(customTimeWindows = mapOf(1 to TimeWindow(0, 1500))) }.validationError())
        assertNull(rule { copy(customTimeWindows = mapOf(7 to TimeWindow(0, 1440))) }.validationError())
    }

    private class InMemoryRepo(initial: List<AlarmRule> = emptyList()) : RuleRepository {
        val state = MutableStateFlow(initial)
        var saveRulesCalls = 0
        override fun getRules() = state
        override suspend fun saveRule(rule: AlarmRule) {}
        override suspend fun deleteRule(ruleId: String) {}
        override suspend fun saveRules(rules: List<AlarmRule>) {
            saveRulesCalls++
            val merged = LinkedHashMap<String, AlarmRule>()
            state.value.forEach { merged[it.id] = it }
            rules.forEach { merged[it.id] = it }
            state.value = merged.values.toList()
        }
    }

    @Test fun import_oneBadRuleAmongGood_savesNothing() = runBlocking {
        val repo = InMemoryRepo()
        val json = RuleSerialization.serializeRules(
            listOf(rule("a"), rule("b") { copy(endTimeMinute = 2000) }, rule("c"))
        )
        val result = ImportRulesUseCase(repo)(json)
        assertTrue(result.isFailure)
        assertEquals(0, repo.saveRulesCalls)
        assertTrue(repo.state.value.isEmpty())
    }

    @Test fun import_malformedJson_savesNothing() = runBlocking {
        val repo = InMemoryRepo()
        assertTrue(ImportRulesUseCase(repo)("not json").isFailure)
        assertEquals(0, repo.saveRulesCalls)
    }

    @Test fun import_duplicateIds_lastWins() = runBlocking {
        val repo = InMemoryRepo()
        val json = RuleSerialization.serializeRules(
            listOf(rule("a") { copy(ruleName = "first") }, rule("a") { copy(ruleName = "second") })
        )
        assertEquals(1, ImportRulesUseCase(repo)(json).getOrThrow())
        assertEquals(listOf("second"), repo.state.value.map { it.ruleName })
    }

    @Test fun preview_countsNewReplacedAndMuting_withoutWriting() = runBlocking {
        val repo = InMemoryRepo(listOf(rule("old")))
        val json = RuleSerialization.serializeRules(
            listOf(rule("old"), rule("fresh") { copy(muteOutsideSchedule = true) })
        )
        val preview = ImportRulesUseCase(repo).preview(json).getOrThrow()
        assertEquals(1, preview.newCount)
        assertEquals(1, preview.replacedCount)
        assertEquals(listOf("fresh"), preview.mutingRules.map { it.id })
        assertEquals(0, repo.saveRulesCalls)
    }

    @Test fun commit_savesPreviewedRulesInOneWrite() = runBlocking {
        val repo = InMemoryRepo()
        val useCase = ImportRulesUseCase(repo)
        val preview = useCase.preview(RuleSerialization.serializeRules(listOf(rule("a"), rule("b")))).getOrThrow()
        assertEquals(2, useCase.commit(preview).getOrThrow())
        assertEquals(1, repo.saveRulesCalls)
        assertEquals(2, repo.getRules().first().size)
    }

    @Test fun import_endMinute1440_accepted() = runBlocking {
        val repo = InMemoryRepo()
        val json = RuleSerialization.serializeRules(listOf(rule("a") { copy(endTimeMinute = 1440) }))
        assertTrue(ImportRulesUseCase(repo)(json).isSuccess)
    }

    @Test fun parseRule_roundTripsThroughSerializeRule() {
        val original = rule("a") { copy(customTimeWindows = mapOf(2 to TimeWindow(60, 120)), matchWholeWord = true) }
        assertEquals(original, RuleSerialization.parseRule(RuleSerialization.serializeRule(original)))
    }

    @Test fun unreadableStoredJson_isHandedToBackupAndReadsAsEmpty() {
        var saved: String? = null
        val result = parseRulesOrBackup("{broken") { saved = it }
        assertTrue(result.isEmpty())
        assertEquals("{broken", saved)
    }

    @Test fun readableOrMissingStoredJson_isNotBackedUp() {
        var saved: String? = null
        assertTrue(parseRulesOrBackup(null) { saved = it }.isEmpty())
        assertEquals(1, parseRulesOrBackup(RuleSerialization.serializeRules(listOf(rule()))) { saved = it }.size)
        assertNull(saved)
    }
}
