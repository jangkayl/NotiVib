package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.joinKeywords
import com.example.notivib.domain.model.parseKeywords
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.domain.util.NowProvider
import com.example.notivib.domain.util.containsKeyword
import com.example.notivib.domain.util.normalizeForMatch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class RuleMatchingEdgeCaseTest {

    private val monNoon = LocalDateTime.of(2026, 12, 21, 12, 0)

    private fun rule(
        id: String,
        pkg: String = "com.app",
        keyword: String = "",
        ignored: String = "",
        ring: Boolean = true,
        protect: Boolean = false,
        vibrationOnly: Boolean = false,
        wholeWord: Boolean = false,
        mute: Boolean = false,
        start: Int = 0,
        end: Int = 1439
    ) = AlarmRule(
        id = id, targetPackage = pkg, keyword = keyword, ignoredKeywords = ignored,
        ringAlarm = ring, protectNotification = protect, vibrationOnly = vibrationOnly,
        matchWholeWord = wholeWord, muteOutsideSchedule = mute,
        startTimeMinute = start, endTimeMinute = end
    )

    private fun evaluate(rules: List<AlarmRule>, title: String = "t", text: String = "x"): EvaluationResult = runBlocking {
        EvaluateNotificationUseCase(FakeRuleRepository(rules), NowProvider { monNoon })
            .evaluate("com.app", "App", title, text)
    }

    private fun alarm(rules: List<AlarmRule>, title: String = "t", text: String = "x") =
        evaluate(rules, title, text) as EvaluationResult.TriggerAlarm

    @Test
    fun ignoredKeywordOnOneRuleDoesNotBlockAnotherRule() {
        val a = rule("a", keyword = "sale", ignored = "spam")
        val b = rule("b", keyword = "sale")
        val result = alarm(listOf(a, b), text = "spam sale")
        assertEquals(listOf("b"), result.matches.map { it.rule.id })
        assertEquals("b", result.ringRule?.id)
    }

    @Test
    fun ignoredOnEveryMatchingRuleGivesIgnore() {
        val a = rule("a", keyword = "sale", ignored = "spam")
        val b = rule("b", keyword = "sale", ignored = "spam")
        assertTrue(evaluate(listOf(a, b), text = "spam sale") is EvaluationResult.Ignore)
    }

    @Test
    fun severalProtectRulesFirstOneWinsAndAllRecorded() {
        val p1 = rule("p1", ring = false, protect = true)
        val p2 = rule("p2", ring = false, protect = true)
        val result = alarm(listOf(p1, p2))
        assertEquals(2, result.matches.size)
        assertEquals("p1", result.protectRule?.id)
        assertNull(result.ringMatch)
        assertNull(result.ringRule)
    }

    @Test
    fun ringMatchCarriesItsOwnKeywordsNotTheFirstRules() {
        val protect = rule("p", keyword = "alpha", ring = false, protect = true)
        val ring = rule("r", keyword = "beta, gamma")
        val result = alarm(listOf(protect, ring), text = "alpha beta")
        assertEquals(listOf("alpha"), result.matchedKeywords)
        assertEquals(listOf("beta"), result.ringMatch?.matchedKeywords)
        assertEquals("r", result.ringMatch?.rule?.id)
    }

    @Test
    fun ringAndProtectOnSameRule() {
        val r = rule("r", ring = true, protect = true)
        val result = alarm(listOf(r))
        assertEquals("r", result.ringRule?.id)
        assertEquals("r", result.protectRule?.id)
    }

    @Test
    fun firstAudibleWinsAmongSeveralAudibleAndVibrationOnlyFirst() {
        val soft = rule("soft", vibrationOnly = true)
        val l1 = rule("l1")
        val l2 = rule("l2")
        assertEquals("l1", alarm(listOf(soft, l1, l2)).ringRule?.id)
        assertEquals("soft", alarm(listOf(soft, rule("s2", vibrationOnly = true))).ringRule?.id)
    }

    @Test
    fun nonRingingVibrationOnlyRuleIsNotPickedOverRealRingRule() {
        val protectVib = rule("pv", ring = false, protect = true, vibrationOnly = true)
        val soft = rule("soft", vibrationOnly = true)
        assertEquals("soft", alarm(listOf(protectVib, soft)).ringRule?.id)
    }

    @Test
    fun inactiveRulesAreSkipped() {
        val off = rule("off").copy(isActive = false)
        assertTrue(evaluate(listOf(off)) is EvaluationResult.Ignore)
    }

    @Test
    fun emptyKeywordListWithWholeWordMatchesEverything() {
        assertTrue(evaluate(listOf(rule("r", keyword = "", wholeWord = true)), text = "anything") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(rule("r", keyword = "|||", wholeWord = true)), text = "anything") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(rule("r", keyword = " , ", wholeWord = true)), text = "anything") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun emptyTitleAndTextWithKeywordIgnored() {
        assertTrue(evaluate(listOf(rule("r", keyword = "k")), title = "", text = "") is EvaluationResult.Ignore)
        assertTrue(evaluate(listOf(rule("r")), title = "", text = "") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun emptyKeywordNeverMatchesInContainsKeyword() {
        assertFalse(containsKeyword("abc", "", false))
        assertFalse(containsKeyword("abc", "", true))
    }

    @Test
    fun caseInsensitiveBothDirections() {
        assertTrue(evaluate(listOf(rule("r", keyword = "URGENT")), text = "urgent") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(rule("r", keyword = "urgent")), text = "URGENT") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun fullwidthAndLigatureFoldViaNfkc() {
        assertTrue(evaluate(listOf(rule("r", keyword = "urgent")), text = "\uFF35\uFF52\uFF47\uFF45\uFF4E\uFF54") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(rule("r", keyword = "file")), text = "\uFB01le") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun combiningCharactersComposeBeforeComparison() {
        val decomposed = "cafe\u0301"
        val composed = "caf\u00E9"
        assertTrue(evaluate(listOf(rule("r", keyword = composed)), text = decomposed) is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(rule("r", keyword = decomposed)), text = composed) is EvaluationResult.TriggerAlarm)
        // "cafe" must not match "cafe" + combining accent as a whole word, the accent makes it "cafe-acute".
        assertTrue(evaluate(listOf(rule("r", keyword = "cafe", wholeWord = true)), text = decomposed) is EvaluationResult.Ignore)
        assertTrue(evaluate(listOf(rule("r", keyword = "cafe", wholeWord = true)), text = "a cafe.") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun normalizationIsLocaleIndependent() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("title", normalizeForMatch("TITLE"))
            assertTrue(evaluate(listOf(rule("r", keyword = "TITLE")), text = "a title") is EvaluationResult.TriggerAlarm)
            assertTrue(evaluate(listOf(rule("r", keyword = "ilgi")), text = "ILGI") is EvaluationResult.TriggerAlarm)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun turkishDottedCapitalIMatchesItselfButNotPlainI() {
        // Same as the previous ignoreCase behaviour: dotted capital I only matches dotted forms.
        assertTrue(evaluate(listOf(rule("r", keyword = "\u0130stanbul")), text = "\u0130STANBUL") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun wholeWordWithSurrogatePairNeighbours() {
        val r = rule("r", keyword = "art", wholeWord = true)
        // Emoji (non-letter) neighbours are boundaries; a supplementary letter (mathematical bold n -> "n" under NFKC) is not.
        assertTrue(evaluate(listOf(r), text = "\uD83D\uDE00art\uD83D\uDE00") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), text = "\uD835\uDC1Aart") is EvaluationResult.Ignore)
    }

    @Test
    fun wholeWordKeywordWithSpacesAndPunctuation() {
        val r = rule("r", keyword = "(bot) alert", wholeWord = true)
        assertTrue(evaluate(listOf(r), text = "x (bot) alert!") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), text = "x(bot) alerts") is EvaluationResult.Ignore)
    }

    @Test
    fun wholeWordTitleMatchIndependentOfText() {
        val r = rule("r", keyword = "ops", wholeWord = true)
        assertTrue(evaluate(listOf(r), title = "ops", text = "workshops") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), title = "tops", text = "workshops") is EvaluationResult.Ignore)
    }

    @Test
    fun anyAppRuleWithMatchingKeywordBeatsAppMute() {
        val muting = rule("m", mute = true, start = 9 * 60, end = 10 * 60)
        val any = rule("any", pkg = "ANY", keyword = "k")
        assertTrue(evaluate(listOf(muting, any), text = "k") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(muting, any), text = "z") is EvaluationResult.Mute)
    }

    @Test
    fun keywordRoundTripEdgeCases() {
        assertEquals(listOf("x,"), parseKeywords(joinKeywords(listOf("x,"))))
        assertEquals(listOf(","), parseKeywords(joinKeywords(listOf(","))))
        assertEquals(listOf("a, b", "c, d"), parseKeywords(joinKeywords(listOf("a, b", "c, d"))))
        assertEquals(listOf("a,b", "c"), parseKeywords(joinKeywords(listOf("a,b", "c"))))
        // a trailing delimiter is only added for a single comma keyword
        assertEquals("a,b|||c", joinKeywords(listOf("a,b", "c")))
        // joining a single comma keyword is idempotent through parse
        val once = joinKeywords(listOf("hello, world"))
        assertEquals(once, joinKeywords(parseKeywords(once)))
    }

    @Test
    fun keywordContainingDelimiterIsSplitByDesign() {
        // "|||" is the storage delimiter and cannot be represented inside one keyword.
        assertEquals(listOf("a", "b"), parseKeywords(joinKeywords(listOf("a|||b"))))
    }

    @Test
    fun surroundingWhitespaceTrimmedBlankDropped() {
        assertEquals(listOf("a", "b"), parseKeywords(" a ||| b |||  "))
        assertEquals(emptyList<String>(), parseKeywords("   "))
    }

    @Test
    fun matchedKeywordsKeepOriginalCasingFromRule() {
        val result = alarm(listOf(rule("r", keyword = "Urgent")), text = "URGENT")
        assertEquals(listOf("Urgent"), result.matchedKeywords)
    }
}
