package com.example.notivib

import com.example.notivib.framework.utils.MessageSnapshot
import com.example.notivib.framework.utils.NotificationInput
import com.example.notivib.framework.utils.NotificationTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Attacks the "real message silently dropped" risk in the dedupe / noise / first-sight logic. */
class NotificationPipelineGapTest {

    private fun msg(time: Long, body: String, sender: String = "Alice") = MessageSnapshot(time, sender, body)

    private fun chat(messages: List<MessageSnapshot>, key: String = "k", title: String = "#general", noise: Boolean = false) =
        NotificationInput(key, "com.slack", messages.last().time, title, title, "", messages.last().body, "", messages, null, noise)

    private fun plain(text: String, postTime: Long, key: String = "k", noise: Boolean = false) =
        NotificationInput(key, "com.bank", postTime, "Alert", "", "", text, "", null, null, noise)

    private fun inbox(vararg lines: String, key: String = "k") =
        NotificationInput(key, "com.teams", 1, "Teams", "", "", "new", "", null, lines.toList(), false)

    @Test
    fun messaging_sameTextTwiceWithDistinctTimestamps_secondIsNew() {
        val t = NotificationTracker()
        val a = listOf(msg(1, "urgent"))
        assertNotNull(t.plan(chat(a), 0))
        assertEquals(listOf(msg(2, "urgent")), t.plan(chat(a + msg(2, "urgent")), 0)!!.units)
    }

    @Test
    fun messaging_historyWindowRolls_onlyTheAppendedMessageIsNew() {
        val t = NotificationTracker()
        val w1 = listOf(msg(1, "a"), msg(2, "b"), msg(3, "c"))
        t.plan(chat(w1), 0)
        val w2 = listOf(msg(2, "b"), msg(3, "c"), msg(4, "d"))
        assertEquals(listOf(msg(4, "d")), t.plan(chat(w2), 0)!!.units)
        val w3 = listOf(msg(3, "c"), msg(4, "d"), msg(5, "c"))
        assertEquals(listOf(msg(5, "c")), t.plan(chat(w3), 0)!!.units)
    }

    @Test
    fun messaging_fullRollWithNoOverlap_allNew() {
        val t = NotificationTracker()
        t.plan(chat(listOf(msg(1, "a"), msg(2, "b"))), 0)
        assertEquals(2, t.plan(chat(listOf(msg(3, "c"), msg(4, "d"))), 0)!!.units.size)
    }

    @Test
    fun messaging_ownReplyInHistory_isNotReEvaluatedWhenOtherPersonWritesAgain() {
        val t = NotificationTracker()
        val h = listOf(msg(1, "urgent"), msg(2, "on it", sender = "Me"))
        t.plan(chat(h), 0)
        val plan = t.plan(chat(h + msg(3, "thanks")), 0)!!
        assertEquals(listOf(msg(3, "thanks")), plan.units)
    }

    @Test
    fun slackChannelNameInTitle_repostWithNoNewMessageDoesNotRealarm() {
        val t = NotificationTracker()
        val h = listOf(msg(1, "lunch?"))
        assertTrue(t.plan(chat(h, title = "#critical"), 0)!!.searchText.contains("#critical"))
        assertNull(t.plan(chat(h, title = "#critical"), 0))
    }

    @Test
    fun removedAndRepostedKey_messagingHistoryRepostedAsFirstSightStillYieldsNewest() {
        val t = NotificationTracker()
        val h = listOf(msg(1, "a"), msg(2, "b"))
        t.plan(chat(h), 0)
        t.forget("k")
        assertEquals(listOf(msg(2, "b")), t.plan(chat(h), 100)!!.units)
    }

    @Test
    fun restartCatchUp_firstSightAfterRestart_includesUnhandledOlderMessages() {
        // New tracker (process restart), lastProcessedAt = 15: m1 handled, m2/m3 not.
        val h = listOf(msg(10, "m1"), msg(20, "m2"), msg(30, "m3"))
        assertEquals(listOf(msg(20, "m2"), msg(30, "m3")), NotificationTracker().plan(chat(h), 15)!!.units)
    }

    @Test
    fun trackerEviction_defaultCapIs500() {
        val t = NotificationTracker()
        for (i in 1..501) t.plan(plain("t", 1, key = "k$i"), 0)
        assertNotNull(t.plan(plain("t", 1, key = "k1"), 0)) // evicted: re-evaluated, not lost
        assertNull(t.plan(plain("t", 1, key = "k501"), 0))
    }

    @Test
    fun noiseSummaryThenNonNoiseSameContent_isStillEvaluated() {
        // Summary posted while a child was active (noise), child dismissed, summary reposted unchanged.
        val t = NotificationTracker()
        assertNotNull(t.plan(plain("3 new messages", 1, noise = true), 0))
        assertNotNull(t.plan(plain("3 new messages", 2, noise = false), 0))
    }

    @Test
    fun noiseKeywordNotificationWithChangedText_isReadAgain() {
        val t = NotificationTracker()
        assertNotNull(t.plan(plain("call", 1, noise = true), 0))
        assertNotNull(t.plan(plain("call critical", 2, noise = true), 0))
        assertNull(t.plan(plain("call critical", 3, noise = true), 0))
    }

    // Gaps found by the tester, now fixed.

    @Test
    fun plain_sameTextTwiceWithDistinctPostTimes_secondIsEvaluated() {
        val t = NotificationTracker()
        assertNotNull(t.plan(plain("Your code is 123456", 1), 0))
        assertNotNull(t.plan(plain("Your code is 123456", 2), 0))
    }

    @Test
    fun messaging_sameTextSameTimestampTwice_secondIsNew() {
        val t = NotificationTracker()
        t.plan(chat(listOf(msg(0, "urgent"))), 0)
        assertNotNull(t.plan(chat(listOf(msg(0, "urgent"), msg(0, "urgent"))), 0))
    }

    @Test
    fun inbox_fullWindowRollingRepeatedLine_isNew() {
        val t = NotificationTracker()
        t.plan(inbox("ok", "x", "y", "z", "w"), 0)
        assertEquals(listOf("ok"), t.plan(inbox("x", "y", "z", "w", "ok"), 0)!!.units.map { it.body })
    }

    @Test
    fun plain_identicalPostIsARepost_andOnlyAlertOnceMakesLaterPostsReposts() {
        val t = NotificationTracker()
        assertNotNull(t.plan(plain("Spent 5", 1), 0))
        assertNull(t.plan(plain("Spent 5", 1), 0))
        fun quiet(time: Long) = NotificationInput("q", "com.dl", time, "Alert", "", "", "same", "", null, null, false, onlyAlertOnce = true)
        assertNotNull(t.plan(quiet(1), 0))
        assertNull(t.plan(quiet(2), 0))
    }

    @Test
    fun editedLastMessage_onlyTheEditedOneIsNew() {
        val t = NotificationTracker()
        t.plan(chat(listOf(msg(1, "a"), msg(2, "b"))), 0)
        assertEquals(listOf(msg(2, "b!")), t.plan(chat(listOf(msg(1, "a"), msg(2, "b!"))), 0)!!.units)
    }

    @Test
    fun messageFirstSeenWhileNoise_isEvaluatedAgainWhenItStopsBeingNoise() {
        val t = NotificationTracker()
        val h = listOf(msg(1, "hello"))
        assertNotNull(t.plan(chat(h, noise = true), 0))
        assertEquals(h, t.plan(chat(h), 0)!!.units)
    }

    @Test
    fun cursorNeverMovesPastAFailedNotification() {
        val c = com.example.notivib.framework.utils.ProcessedCursor()
        assertEquals(50L, c.limit(50))
        c.fail("a", 40)
        assertEquals(39L, c.limit(50))
        c.fail("b", 30)
        assertEquals(29L, c.limit(100))
        c.clear("b")
        assertEquals(39L, c.limit(100))
        c.clear("a")
        assertEquals(100L, c.limit(100))
    }
}
