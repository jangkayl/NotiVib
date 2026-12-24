package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.repository.ProtectedNotice
import com.example.notivib.domain.repository.buildNotices
import com.example.notivib.domain.repository.parseNotices
import com.example.notivib.domain.repository.protectedNoticeKey
import com.example.notivib.domain.repository.upsertNoticeInList
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.domain.util.NowProvider
import com.example.notivib.domain.util.protectedNoticeLine
import com.example.notivib.framework.utils.MessageSnapshot
import com.example.notivib.framework.utils.NoiseSignals
import com.example.notivib.framework.utils.NotificationInput
import com.example.notivib.framework.utils.NotificationTracker
import com.example.notivib.framework.utils.isNoise
import com.example.notivib.framework.utils.newLines
import com.example.notivib.framework.utils.newMessages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NotificationPipelineTest {

    private fun msg(time: Long, body: String, sender: String = "Alice") = MessageSnapshot(time, sender, body)

    private fun chat(
        key: String = "0|com.slack|1|null|1",
        messages: List<MessageSnapshot>,
        title: String = "#critical",
        text: String = messages.lastOrNull()?.body ?: "",
        noise: Boolean = false
    ) = NotificationInput(
        key = key, packageName = "com.slack", postTime = messages.lastOrNull()?.time ?: 0L, title = title,
        conversationTitle = title, subText = "", text = text, bigText = "",
        messages = messages, inboxLines = null, isNoise = noise
    )

    private fun plain(
        key: String = "0|com.bank|1|null|1",
        title: String = "Transaction alert",
        text: String,
        postTime: Long = 1L,
        noise: Boolean = false
    ) = NotificationInput(
        key = key, packageName = "com.bank", postTime = postTime, title = title, conversationTitle = "",
        subText = "", text = text, bigText = "", messages = null, inboxLines = null, isNoise = noise
    )

    // newMessages

    @Test
    fun knownKey_returnsOnlyMessagesAbsentFromPrevious() {
        val old = listOf(msg(1, "urgent"))
        val now = old + msg(2, "ok thanks")
        assertEquals(listOf(msg(2, "ok thanks")), newMessages(old, now, 0))
    }

    @Test
    fun knownKey_lateTimestampedMessageIsStillNew() {
        val old = listOf(msg(100, "a"), msg(200, "b"))
        val now = old + msg(50, "late")
        assertEquals(listOf(msg(50, "late")), newMessages(old, now, 1_000))
    }

    @Test
    fun knownKey_editedMessageIsNew() {
        val old = listOf(msg(1, "urgent"))
        val edited = listOf(msg(1, "urgent: fixed"))
        assertEquals(edited, newMessages(old, edited, 0))
    }

    @Test
    fun firstSight_newestAlwaysIncludedPlusNewerThanLastProcessed() {
        val all = listOf(msg(10, "old"), msg(20, "mid"), msg(30, "new"))
        assertEquals(listOf(msg(30, "new")), newMessages(null, all, 30))
        assertEquals(listOf(msg(20, "mid"), msg(30, "new")), newMessages(null, all, 15))
    }

    @Test
    fun firstSight_clockBehindStillIncludesNewest() {
        assertEquals(listOf(msg(5, "x")), newMessages(null, listOf(msg(5, "x")), 1_000_000))
    }

    @Test
    fun newLines_diffsAsMultiset() {
        assertEquals(listOf("c"), newLines(listOf("a", "b"), listOf("a", "b", "c")))
        assertEquals(listOf("a"), newLines(listOf("a"), listOf("a", "a")))
        assertEquals(listOf("a", "b"), newLines(null, listOf("a", "b")))
    }

    // tracker

    @Test
    fun urgentThenOk_secondUpdateIsEvaluatedWithoutTheOldMessage() {
        val tracker = NotificationTracker()
        val first = tracker.plan(chat(messages = listOf(msg(1, "urgent"))), 0)
        assertNotNull(first)
        val second = tracker.plan(chat(messages = listOf(msg(1, "urgent"), msg(2, "ok thanks"))), 0)!!
        assertEquals(listOf(msg(2, "ok thanks")), second.units)
        assertFalse(second.searchText.contains("urgent"))
        assertTrue(second.searchText.contains("#critical"))
        assertTrue(second.searchText.contains("ok thanks"))
    }

    @Test
    fun conversationTitleAndSenderStaySearchable() {
        val plan = NotificationTracker().plan(chat(messages = listOf(msg(1, "deploy", sender = "alerts-bot")), title = "#citical"), 0)!!
        assertTrue(plan.searchText.contains("#citical"))
        assertTrue(plan.searchText.contains("alerts-bot"))
    }

    @Test
    fun unchangedRepost_doesNothing() {
        val tracker = NotificationTracker()
        val input = chat(messages = listOf(msg(1, "hi")))
        assertNotNull(tracker.plan(input, 0))
        assertNull(tracker.plan(input, 0))
        val p = plain(text = "Spent 5")
        assertNotNull(tracker.plan(p, 0))
        assertNull(tracker.plan(p, 0))
    }

    @Test
    fun changedPlainContent_isEvaluatedAgain() {
        val tracker = NotificationTracker()
        assertNotNull(tracker.plan(plain(text = "Spent 5"), 0))
        assertNotNull(tracker.plan(plain(text = "Spent 6", postTime = 2), 0))
    }

    @Test
    fun removedNotification_sameContentIsNewAgain() {
        val tracker = NotificationTracker()
        val p = plain(text = "Spent 5")
        assertNotNull(tracker.plan(p, 0))
        tracker.forget(p.key)
        assertNotNull(tracker.plan(p, 0))
    }

    @Test
    fun forgetAfterFailure_retriesTheSameMessage() {
        val tracker = NotificationTracker()
        val input = chat(messages = listOf(msg(1, "urgent")))
        assertNotNull(tracker.plan(input, 0))
        tracker.forget(input.key)
        assertEquals(listOf(msg(1, "urgent")), tracker.plan(input, 0)!!.units)
    }

    @Test
    fun noise_isHandledOncePerKeyUntilRemoved() {
        val tracker = NotificationTracker()
        val n = plain(key = "k", title = "Call", text = "00:01", noise = true)
        assertNotNull(tracker.plan(n, 0))
        assertNull(tracker.plan(plain(key = "k", title = "Call", text = "00:02", noise = true), 0))
        tracker.forget("k")
        assertNotNull(tracker.plan(n, 0))
    }

    @Test
    fun keyMapIsCapped() {
        val tracker = NotificationTracker(maxKeys = 3)
        for (i in 1..5) tracker.plan(plain(key = "k$i", text = "t"), 0)
        // k1 was evicted, so identical content on k1 is first sight again; k5 is still known.
        assertNotNull(tracker.plan(plain(key = "k1", text = "t"), 0))
        assertNull(tracker.plan(plain(key = "k5", text = "t"), 0))
    }

    @Test
    fun inboxLines_onlyNewLinesAreUnits() {
        val tracker = NotificationTracker()
        fun inbox(vararg lines: String) = NotificationInput(
            "k", "com.mail", 1, "Mail", "", "", "2 new", "", null, lines.toList(), false
        )
        assertEquals(2, tracker.plan(inbox("a", "b"), 0)!!.units.size)
        assertEquals(listOf("c"), tracker.plan(inbox("a", "b", "c"), 0)!!.units.map { it.body })
    }

    // noise signals

    @Test
    fun noiseSignals() {
        assertFalse(NoiseSignals().isNoise())
        assertTrue(NoiseSignals(ongoing = true).isNoise())
        assertTrue(NoiseSignals(foregroundService = true).isNoise())
        assertTrue(NoiseSignals(progress = true).isNoise())
        assertTrue(NoiseSignals(media = true).isNoise())
        assertTrue(NoiseSignals(category = "transport").isNoise())
        assertTrue(NoiseSignals(groupSummaryWithChild = true).isNoise())
        assertFalse(NoiseSignals(category = "msg").isNoise())
    }

    // evaluator + noise

    private val monNoon = LocalDateTime.of(2026, 12, 21, 12, 0)

    private fun rule(id: String, pkg: String = "ANY", keyword: String = "", ring: Boolean = true, protect: Boolean = false, mute: Boolean = false, start: Int = 0, end: Int = 1439) =
        AlarmRule(
            id = id, ruleName = id, targetPackage = pkg, keyword = keyword, ringAlarm = ring,
            protectNotification = protect, muteOutsideSchedule = mute, startTimeMinute = start, endTimeMinute = end
        )

    private fun evaluate(rules: List<AlarmRule>, text: String, noise: Boolean): EvaluationResult = runBlocking {
        EvaluateNotificationUseCase(FakeRuleRepository(rules), NowProvider { monNoon })
            .evaluate("com.teams", "Teams", "Chat", text, noise)
    }

    @Test
    fun interceptAllIgnoresNoise_butKeywordRuleStillMatches() {
        val interceptAll = rule("all", protect = true)
        assertTrue(evaluate(listOf(interceptAll), "On a call", noise = true) is EvaluationResult.Ignore)
        assertTrue(evaluate(listOf(interceptAll), "hello", noise = false) is EvaluationResult.TriggerAlarm)
        val keyword = rule("kw", keyword = "call")
        assertTrue(evaluate(listOf(interceptAll, keyword), "On a call", noise = true) is EvaluationResult.TriggerAlarm)
    }

    @Test
    fun noiseIsNeverMuted() {
        val muting = rule("m", pkg = "com.teams", keyword = "zzz", mute = true, start = 0, end = 60)
        assertTrue(evaluate(listOf(muting), "x", noise = false) is EvaluationResult.Mute)
        assertTrue(evaluate(listOf(muting), "x", noise = true) is EvaluationResult.Ignore)
    }

    @Test
    fun historyLabelsTheRingingRuleNotAProtectOnlyRuleListedFirst() {
        val protectOnly = rule("protect-only", ring = false, protect = true)
        val ringing = rule("ringing")
        val result = evaluate(listOf(protectOnly, ringing), "x", noise = false) as EvaluationResult.TriggerAlarm
        assertEquals("ringing", result.loggedRule.id)
        val onlyProtect = evaluate(listOf(protectOnly), "x", noise = false) as EvaluationResult.TriggerAlarm
        assertEquals("protect-only", onlyProtect.loggedRule.id)
    }

    // notices

    @Test
    fun twoSameTitleAlertsGiveTwoNotices() {
        val units = listOf(MessageSnapshot(10, "", "Spent 5"), MessageSnapshot(20, "", "Spent 9"))
        val notices = buildNotices("0|com.bank|1|null|1", "com.bank", "Bank", "Transaction alert", "Rule", units, 99)
        assertEquals(2, notices.size)
        assertNotEquals(notices[0].key, notices[1].key)
        var list = emptyList<ProtectedNotice>()
        notices.forEach { list = upsertNoticeInList(list, it).first }
        assertEquals(2, list.size)
        assertEquals("Spent 9", list.first().text)
    }

    @Test
    fun repostedMessageIsIdempotentInStorage() {
        val units = listOf(MessageSnapshot(10, "Alice", "hi"))
        val a = buildNotices("k", "p", "App", "T", "R", units, 99)
        var list = upsertNoticeInList(emptyList(), a[0]).first
        list = upsertNoticeInList(list, buildNotices("k", "p", "App", "T", "R", units, 99)[0]).first
        assertEquals(1, list.size)
    }

    @Test
    fun workProfileCopiesDoNotCollide() {
        val u = listOf(MessageSnapshot(10, "", "hi"))
        val a = buildNotices("0|com.teams|1|null|1", "com.teams", "Teams", "T", "R", u, 1)[0]
        val b = buildNotices("10|com.teams|1|null|1", "com.teams", "Teams", "T", "R", u, 1)[0]
        assertNotEquals(a.key, b.key)
    }

    @Test
    fun noticeUsesSenderPrefixAndFallbacks() {
        val n = buildNotices("k", "pkg", "", "", "R", listOf(MessageSnapshot(0, "Alice", "hi")), 55)[0]
        assertEquals("Alice: hi", n.text)
        assertEquals("No Title", n.title)
        assertEquals("pkg", n.appName)
        assertEquals(55L, n.timeMillis)
        assertEquals("No Content", buildNotices("k", "p", "A", "T", "R", listOf(MessageSnapshot(5, "", "")), 1)[0].text)
    }

    @Test
    fun storedLegacyNoticesStillParse() {
        val json = """[{"key":"com.slack|general","notifId":7,"packageName":"com.slack","appName":"Slack","title":"general","text":"old","timeMillis":5,"ruleName":"r"}]"""
        val parsed = parseNotices(json)
        assertEquals(1, parsed.size)
        assertEquals("com.slack|general", parsed[0].key)
    }

    @Test
    fun keyIsStable() {
        assertEquals(protectedNoticeKey("k", 1, "a", "b"), protectedNoticeKey("k", 1, "a", "b"))
        assertNotEquals(protectedNoticeKey("k", 1, "a", "b"), protectedNoticeKey("k", 1, "a", "c"))
    }

    @Test
    fun statusLineDoesNotRepeatTitleAndKeepsAngleBrackets() {
        assertEquals("Chat · 1 < 2", protectedNoticeLine("Chat", "Chat: 1 < 2"))
        assertEquals("only body", protectedNoticeLine("No Title", "only body"))
        assertEquals("Chat", protectedNoticeLine("Chat", "chat"))
    }
}
