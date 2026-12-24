package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.domain.util.NowProvider
import com.example.notivib.framework.utils.MessageSnapshot
import com.example.notivib.framework.utils.NotificationInput
import com.example.notivib.framework.utils.NotificationTracker
import com.example.notivib.framework.utils.ProcessingPlan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** Messages that used to be missed: each case was reproduced before it was fixed. */
class EngineRegressionTest {

    private fun rule(keyword: String, ignored: String = "") = AlarmRule(
        id = "r", targetPackage = "ANY", keyword = keyword, ignoredKeywords = ignored,
        startTimeMinute = 0, endTimeMinute = 0
    )

    private fun evaluate(rule: AlarmRule, plan: ProcessingPlan, title: String = plan.title) = runBlocking {
        EvaluateNotificationUseCase(FakeRuleRepository(listOf(rule)), NowProvider { LocalDateTime.of(2026, 1, 5, 12, 0) })
            .evaluate("com.a", "A", title, plan.searchText, plan.isNoise, plan.segments)
    }

    private fun plain(text: String) =
        NotificationTracker().plan(NotificationInput("k", "com.a", 1, "t", "", "", text, "", null, null, false), 0)!!

    private fun chat(vararg bodies: String, conversation: String = ""): ProcessingPlan {
        val messages = bodies.mapIndexed { i, body -> MessageSnapshot(10L + i, "s", body) }
        val input = NotificationInput(
            "k", "com.a", 10L + bodies.size, "t", conversation, "", bodies.last(), "", messages, null, false
        )
        return NotificationTracker().plan(input, lastProcessedAt = 1)!!
    }

    private fun assertRings(rule: AlarmRule, text: String) =
        assertTrue(evaluate(rule, plain(text)) is EvaluationResult.TriggerAlarm)

    @Test
    fun oneIgnoredMessageDoesNotSilenceAnUrgentOneInTheSameUpdate() {
        val result = evaluate(rule("urgent", ignored = "lunch"), chat("urgent: server down", "lunch?"))
        assertEquals(0, (result as EvaluationResult.TriggerAlarm).matches.single().segment)
    }

    @Test
    fun theMatchedMessageIsTheOneReported() {
        val result = evaluate(rule("urgent"), chat("hi", "urgent now", "bye"))
        assertEquals(1, (result as EvaluationResult.TriggerAlarm).matches.single().segment)
    }

    @Test
    fun ignoredWordInTheSameMessageStillSuppresses() {
        assertTrue(evaluate(rule("urgent", ignored = "lunch"), chat("urgent lunch", "hello")) is EvaluationResult.Ignore)
    }

    @Test
    fun ignoredWordInTheTitleOrConversationStillSuppressesEveryMessage() {
        val rule = rule("urgent", ignored = "social")
        assertTrue(evaluate(rule, chat("urgent", "urgent"), title = "#social") is EvaluationResult.Ignore)
        assertTrue(evaluate(rule, chat("urgent", "urgent", conversation = "#social")) is EvaluationResult.Ignore)
    }

    @Test
    fun phraseSplitByANewLineMatches() = assertRings(rule("server down"), "server\n  down")

    @Test
    fun straightAndCurlyApostrophesMatch() {
        assertRings(rule("can't log in"), "I can’t log in")
        assertRings(rule("can’t log in"), "I can't log in")
    }

    @Test
    fun invisibleCharactersDoNotHideAKeyword() {
        assertRings(rule("urgent"), "ur\u200Bg\u00ADent")
    }

    private val tracker = NotificationTracker()

    private fun status(text: String, time: Long, reread: Boolean = true) = tracker.plan(
        NotificationInput("k", "p", time, "Monitor", "", "", text, "", null, null, isNoise = true, rereadNoise = reread), 0
    )

    @Test
    fun ongoingNotificationIsReadAgainWhenItsWordsChange() {
        assertNotNull(status("all systems ok", 1))
        assertNotNull(status("server down", 2))
        assertNotNull(status("all systems ok", 3))
        assertNotNull(status("server down", 4))
    }

    @Test
    fun ongoingTimerOrCounterIsNotReadAgain() {
        assertNotNull(status("urgent call 00:01", 1))
        assertNull(status("urgent call 00:02", 2))
        assertNull(status("urgent call 12:59", 3))
    }

    @Test
    fun progressAndMediaAreStillReadOnlyOnce() {
        assertNotNull(status("downloading a", 1, reread = false))
        assertNull(status("downloading b", 2, reread = false))
    }
}
