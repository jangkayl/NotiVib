package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import com.example.notivib.domain.model.joinKeywords
import com.example.notivib.domain.model.parseKeywords
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.domain.util.NowProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RuleMatchingTest {

    // 2026-12-21 is a Monday.
    private val monNoon = LocalDateTime.of(2026, 12, 21, 12, 0)
    private val monMorning = LocalDateTime.of(2026, 12, 21, 7, 0)

    private fun rule(
        id: String,
        pkg: String = "com.app",
        keyword: String = "",
        ignored: String = "",
        ring: Boolean = true,
        protect: Boolean = false,
        vibrationOnly: Boolean = false,
        mute: Boolean = false,
        wholeWord: Boolean = false,
        start: Int = 0,
        end: Int = 1439
    ) = AlarmRule(
        id = id, targetPackage = pkg, keyword = keyword, ignoredKeywords = ignored,
        ringAlarm = ring, protectNotification = protect, vibrationOnly = vibrationOnly,
        muteOutsideSchedule = mute, matchWholeWord = wholeWord,
        startTimeMinute = start, endTimeMinute = end
    )

    private fun evaluate(
        rules: List<AlarmRule>,
        title: String = "t",
        text: String = "x",
        pkg: String = "com.app",
        now: LocalDateTime = monNoon
    ): EvaluationResult = runBlocking {
        EvaluateNotificationUseCase(FakeRuleRepository(rules), NowProvider { now })
            .evaluate(pkg, "App", title, text)
    }

    @Test
    fun protectOnlyRuleBeforeRingRule_givesBothActions() {
        val protectOnly = rule("p", pkg = "ANY", ring = false, protect = true)
        val ring = rule("r", keyword = "urgent")
        val result = evaluate(listOf(protectOnly, ring), text = "urgent now") as EvaluationResult.TriggerAlarm
        assertEquals(2, result.matches.size)
        assertEquals("p", result.rule.id)
        assertEquals("p", result.protectRule?.id)
        assertEquals("r", result.ringRule?.id)
        assertEquals(listOf("urgent"), result.ringMatch?.matchedKeywords)
    }

    @Test
    fun alarmStopsItselfOnlyWhenEveryRingingRuleAsksFor() {
        val stops = rule("s").copy(autoStop = true)
        val stays = rule("k")
        fun autoStop(vararg rules: AlarmRule) = (evaluate(rules.toList()) as EvaluationResult.TriggerAlarm).autoStop
        assertEquals(false, autoStop(stays))
        assertEquals(true, autoStop(stops))
        assertEquals(false, autoStop(stops, stays))
        assertEquals(true, autoStop(stops, rule("p", ring = false, protect = true)))
    }

    @Test
    fun audibleRuleBeatsVibrationOnlyRule() {
        val soft = rule("soft", vibrationOnly = true)
        val loud = rule("loud")
        val result = evaluate(listOf(soft, loud)) as EvaluationResult.TriggerAlarm
        assertEquals("loud", result.ringRule?.id)
        assertEquals("soft", evaluate(listOf(soft)).let { (it as EvaluationResult.TriggerAlarm).ringRule?.id })
    }

    @Test
    fun protectOnlyMatchHasNoRingRule() {
        val result = evaluate(listOf(rule("p", ring = false, protect = true))) as EvaluationResult.TriggerAlarm
        assertNull(result.ringRule)
        assertEquals("p", result.protectRule?.id)
    }

    @Test
    fun anyAppRuleDoesNotDisableMuteForAppRule() {
        val any = rule("any", pkg = "ANY", keyword = "never-matches")
        val muting = rule("m", mute = true, start = 9 * 60, end = 10 * 60)
        assertTrue(evaluate(listOf(any, muting)) is EvaluationResult.Mute)
        // An always-on app rule with a non-matching keyword still suppresses muting.
        val appRule = rule("a", keyword = "never-matches")
        assertTrue(evaluate(listOf(appRule, muting)) is EvaluationResult.Ignore)
    }

    @Test
    fun matchBeatsMute() {
        val muting = rule("m", mute = true, start = 9 * 60, end = 10 * 60)
        val any = rule("any", pkg = "ANY", ring = false, protect = true)
        val result = evaluate(listOf(muting, any))
        assertTrue(result is EvaluationResult.TriggerAlarm)
        assertEquals("any", (result as EvaluationResult.TriggerAlarm).rule.id)
        assertTrue(evaluate(listOf(muting), now = monMorning.withHour(11)) is EvaluationResult.Mute)
    }

    @Test
    fun mathematicalBoldTextMatchesTriggerKeyword() {
        val bold = "\uD835\uDC1E\uD835\uDC27\uD835\uDC2B\uD835\uDC28\uD835\uDC25\uD835\uDC25\uD835\uDC26\uD835\uDC1E\uD835\uDC27\uD835\uDC2D"
        assertEquals(bold.length, 2 * "enrollment".length)
        val result = evaluate(listOf(rule("r", keyword = "enrollment")), text = "Your $bold is open")
        assertTrue(result is EvaluationResult.TriggerAlarm)
        assertEquals(listOf("enrollment"), (result as EvaluationResult.TriggerAlarm).matchedKeywords)
    }

    @Test
    fun mathematicalBoldTextMatchesIgnoredKeyword() {
        val bold = "\uD835\uDC1E\uD835\uDC27\uD835\uDC2B\uD835\uDC28\uD835\uDC25\uD835\uDC25\uD835\uDC26\uD835\uDC1E\uD835\uDC27\uD835\uDC2D"
        val r = rule("r", keyword = "open", ignored = "enrollment")
        assertTrue(evaluate(listOf(r), text = "$bold open") is EvaluationResult.Ignore)
        assertTrue(evaluate(listOf(r), text = "registration open") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun commaKeywordRoundTripsThroughJoinAndParse() {
        assertEquals("hello, world|||", joinKeywords(listOf("hello, world")))
        assertEquals(listOf("hello, world"), parseKeywords(joinKeywords(listOf("hello, world"))))
        assertEquals(listOf("a", "b, c"), parseKeywords(joinKeywords(listOf("a", "b, c"))))
        assertEquals("solo", joinKeywords(listOf("solo")))
        assertEquals("", joinKeywords(emptyList()))
    }

    @Test
    fun commaKeywordSurvivesStorageAndMatchesAsOneKeyword() {
        val stored = RuleSerialization.parseRules(
            RuleSerialization.serializeRules(listOf(rule("r", keyword = joinKeywords(listOf("hello, world")))))
        ).single()
        assertEquals(listOf("hello, world"), parseKeywords(stored.keyword))
        assertTrue(evaluate(listOf(stored), text = "say hello, world") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(stored), text = "hello there") is EvaluationResult.Ignore)
    }

    @Test
    fun legacyCommaListsStillSplit() {
        assertEquals(listOf("a", "b", "c"), parseKeywords("a, b,c"))
    }

    @Test
    fun substringMatchesByDefaultButNotWithWholeWord() {
        assertTrue(evaluate(listOf(rule("r", keyword = "art")), text = "big party") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(rule("r", keyword = "art", wholeWord = true)), text = "big party") is EvaluationResult.Ignore)
        assertTrue(evaluate(listOf(rule("r", keyword = "art", wholeWord = true)), text = "an art show") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun wholeWordBoundariesAtEdgesAndPunctuation() {
        val r = rule("r", keyword = "#channel", wholeWord = true)
        assertTrue(evaluate(listOf(r), text = "new in #channel") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), title = "#channel") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), text = "(#channel)!") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), text = "#channels") is EvaluationResult.Ignore)
        val urgent = rule("u", keyword = "urgent", wholeWord = true)
        assertTrue(evaluate(listOf(urgent), text = "not_urgent1") is EvaluationResult.Ignore)
        assertTrue(evaluate(listOf(urgent), text = "so urgent. now") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun wholeWordRetriesAfterEmbeddedOccurrence() {
        val r = rule("r", keyword = "art", wholeWord = true)
        assertTrue(evaluate(listOf(r), text = "party art") is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun wholeWordAppliesToIgnoredKeywords() {
        val r = rule("r", keyword = "sale", ignored = "art", wholeWord = true)
        assertTrue(evaluate(listOf(r), text = "party sale") is EvaluationResult.TriggerAlarm)
        assertTrue(evaluate(listOf(r), text = "art sale") is EvaluationResult.Ignore)
    }

    @Test
    fun jsonWithoutWholeWordFieldDefaultsToOff() {
        val json = """[{"id":"x","targetPackage":"ANY","keyword":"k","startTimeMinute":0,"endTimeMinute":1439}]"""
        assertFalse(RuleSerialization.parseRules(json).single().matchWholeWord)
    }

    @Test
    fun wholeWordRoundTrips() {
        val parsed = RuleSerialization.parseRules(
            RuleSerialization.serializeRules(listOf(rule("r", wholeWord = true)))
        ).single()
        assertTrue(parsed.matchWholeWord)
    }

    @Test
    fun legacyFirstMatchAccessorsStillWork() {
        val first = rule("first", keyword = "a")
        val result = evaluate(listOf(first, rule("second")), text = "a") as EvaluationResult.TriggerAlarm
        assertSame(first, result.rule)
        assertEquals(listOf("a"), result.matchedKeywords)
    }
}
