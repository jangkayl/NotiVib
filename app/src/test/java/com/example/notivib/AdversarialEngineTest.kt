package com.example.notivib

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.domain.model.isActiveAt
import com.example.notivib.domain.model.nextReminderBoundaries
import com.example.notivib.domain.model.parsePastedRule
import com.example.notivib.domain.repository.MAX_PROTECTED_NOTICES
import com.example.notivib.domain.repository.ProtectedNotice
import com.example.notivib.domain.repository.buildNotices
import com.example.notivib.domain.repository.parseNotices
import com.example.notivib.domain.repository.serializeNotices
import com.example.notivib.domain.repository.upsertNoticeInList
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.domain.usecase.ImportRulesUseCase
import com.example.notivib.domain.util.NowProvider
import com.example.notivib.domain.util.containsKeyword
import com.example.notivib.domain.util.normalizeForMatch
import com.example.notivib.framework.utils.MessageSnapshot
import com.example.notivib.framework.utils.NotificationInput
import com.example.notivib.framework.utils.NotificationTracker
import com.example.notivib.framework.utils.ProcessedCursor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

/** Hostile and random input against the pure parts of the engine. Seeds are fixed so failures replay. */
class AdversarialEngineTest {

    private val junk = listOf(
        "", " ", "\u0000", "\uD800", "\uDC00", "\uFFFD", "…", "|||", ",", "\n", "\u200B", "\u202E",
        "urgent", "URGENT", "𝐮𝐫𝐠𝐞𝐧𝐭", "İ", "ß", "💥", "(.*)+", "%s", "\"}]", "a".repeat(5_000)
    )

    private fun Random.junkText(parts: Int = 6) = (0 until nextInt(parts + 1)).joinToString("") { junk.random(this) }

    private fun rule(keyword: String = "urgent", ignored: String = "", pkg: String = "ANY") = AlarmRule(
        id = "r", targetPackage = pkg, keyword = keyword, ignoredKeywords = ignored,
        startTimeMinute = 0, endTimeMinute = 0
    )

    private fun engine(vararg rules: AlarmRule) =
        EvaluateNotificationUseCase(FakeRuleRepository(rules.toList()), NowProvider { LocalDateTime.of(2026, 1, 5, 12, 0) })

    @Test
    fun floodOfRandomNotificationsNeverThrows() = runBlocking {
        val random = Random(1)
        val tracker = NotificationTracker(maxKeys = 50)
        val engine = engine(rule("urgent|||(.*)+|||💥", "%s|||\u0000"), rule("", pkg = "com.a").copy(matchWholeWord = true))
        repeat(20_000) { i ->
            val messages = if (random.nextBoolean()) List(random.nextInt(4)) {
                MessageSnapshot(random.nextLong(), random.junkText(2), random.junkText(3))
            } else null
            val input = NotificationInput(
                key = "k${random.nextInt(200)}", packageName = "com.a", postTime = if (i % 7 == 0) 0L else i.toLong(),
                title = random.junkText(3), conversationTitle = random.junkText(2), subText = random.junkText(2),
                text = random.junkText(3), bigText = random.junkText(3), messages = messages,
                inboxLines = if (random.nextInt(4) == 0) List(random.nextInt(5)) { random.junkText(2) } else null,
                isNoise = random.nextInt(5) == 0
            )
            tracker.plan(input, random.nextLong(0, 20_000))?.let {
                engine.evaluate("com.a", "A", it.title, it.searchText, it.isNoise)
            }
        }
    }

    @Test
    fun megabyteMessageIsMatchedQuickly() = runBlocking {
        val body = "x".repeat(2_000_000) + " urgent"
        val started = System.currentTimeMillis()
        val result = engine(rule().copy(matchWholeWord = true)).evaluate("com.a", "A", "t", body)
        assertTrue(result is EvaluationResult.TriggerAlarm)
        assertTrue(System.currentTimeMillis() - started < 5_000)
    }

    @Test
    fun wholeWordScanWithThousandsOfNearMissesStaysFast() {
        val haystack = "a".repeat(200_000)
        val started = System.currentTimeMillis()
        assertTrue(!containsKeyword(haystack, "a".repeat(100), wholeWord = true))
        assertTrue(System.currentTimeMillis() - started < 10_000)
    }

    @Test
    fun regexCharactersInKeywordsAreLiteral() = runBlocking {
        val engine = engine(rule("(.*)+"))
        assertTrue(engine.evaluate("com.a", "A", "t", "hello") is EvaluationResult.Ignore)
        assertTrue(engine.evaluate("com.a", "A", "t", "see (.*)+ here") is EvaluationResult.TriggerAlarm)
    }

    /** Apps keep a rolling window of messages; every message appended must come out exactly once. */
    @Test
    fun rollingChatWindowNeverDropsANewMessage() {
        val random = Random(2)
        repeat(2_000) { run ->
            val tracker = NotificationTracker()
            val window = random.nextInt(2, 9)
            var time = 0L
            val history = mutableListOf<MessageSnapshot>()
            val seen = mutableListOf<MessageSnapshot>()
            repeat(20) {
                repeat(random.nextInt(1, window)) {
                    time++
                    history += MessageSnapshot(time, "s", "m${random.nextInt(3)}")
                }
                val input = NotificationInput(
                    "k", "p", time, "t", "", "", "", "", history.takeLast(window), null, false
                )
                // Nothing was handled before the first sight.
                tracker.plan(input, lastProcessedAt = 0L)?.let { seen += it.units }
            }
            assertEquals("run $run", history, seen)
        }
    }

    @Test
    fun trackerStaysBoundedUnderManyKeys() {
        val tracker = NotificationTracker(maxKeys = 100)
        repeat(100_000) {
            tracker.plan(NotificationInput("k$it", "p", 1, "t", "", "", "x", "", null, null, false), 0)
        }
        // The first key was evicted, so it reads as new again.
        assertNotNull(tracker.plan(NotificationInput("k0", "p", 1, "t", "", "", "x", "", null, null, false), 0))
    }

    @Test
    fun cursorNeverPassesAFailedNotification() {
        val random = Random(3)
        val cursor = ProcessedCursor()
        val failed = HashMap<String, Long>()
        repeat(10_000) {
            val key = "k${random.nextInt(20)}"
            val time = random.nextLong(1, 1_000_000)
            if (random.nextInt(3) == 0) {
                cursor.fail(key, time); failed[key] = time
            } else {
                cursor.clear(key); failed.remove(key)
            }
            assertTrue(failed.values.all { cursor.limit(Long.MAX_VALUE) < it })
        }
    }

    private fun Random.schedule(): AlarmRule {
        fun minute() = if (nextInt(4) == 0) listOf(0, 1, 1438, 1439, 1440).random(this) else nextInt(1441)
        return rule().copy(
            startTimeMinute = minute(), endTimeMinute = minute(),
            activeDays = (1..7).filter { nextBoolean() }.toSet().ifEmpty { setOf(1) },
            hasCustomTimeWindows = nextBoolean(),
            customTimeWindows = (1..7).filter { nextInt(3) == 0 }.associateWith { TimeWindow(minute(), minute()) }
        )
    }

    /** The reminder boundaries must agree with the minute-by-minute truth of isActiveAt. */
    @Test
    fun reminderBoundariesAgreeWithIsActiveAt() {
        val random = Random(4)
        val failures = mutableListOf<String>()
        repeat(150) {
            val rule = random.schedule()
            val now = LocalDateTime.of(2026, 1, 5, 0, 0).plusMinutes(random.nextLong(7 * 1440L))
            var expectedStart: LocalDateTime? = null
            var expectedEnd: LocalDateTime? = null
            var t = now
            while (t <= now.plusDays(8) && (expectedStart == null || expectedEnd == null)) {
                val active = rule.isActiveAt(t)
                if (expectedStart == null && active && !rule.isActiveAt(t.minusMinutes(1))) expectedStart = t
                if (expectedEnd == null && active && !rule.isActiveAt(t.plusMinutes(1))) expectedEnd = t
                t = t.plusMinutes(1)
            }
            val (start, end) = rule.nextReminderBoundaries(now)
            if (start != expectedStart || end != expectedEnd) {
                failures += "$rule now=$now got=$start/$end want=$expectedStart/$expectedEnd"
            }
        }
        assertTrue("${failures.size} mismatches, first: ${failures.firstOrNull()}", failures.isEmpty())
    }

    @Test
    fun randomRulesSurviveSerializationRoundTrip() {
        val random = Random(5)
        repeat(2_000) {
            val rule = random.schedule().copy(
                ruleName = random.junkText(), keyword = random.junkText(), ignoredKeywords = random.junkText(),
                ringAlarm = random.nextBoolean(), protectNotification = random.nextBoolean(),
                matchWholeWord = random.nextBoolean(), autoStop = random.nextBoolean()
            )
            assertEquals(listOf(rule), RuleSerialization.parseRules(RuleSerialization.serializeRules(listOf(rule))))
        }
    }

    @Test
    fun corruptedPasteOnlyEverFailsCleanly() {
        val random = Random(6)
        val good = RuleSerialization.serializeRule(rule()).toString()
        repeat(5_000) {
            val cut = random.nextInt(good.length)
            val mangled = good.substring(0, cut) + junk.random(random) + good.substring(minOf(good.length, cut + random.nextInt(8)))
            parsePastedRule(mangled)
            normalizeForMatch(mangled)
        }
    }

    @Test
    fun deeplyNestedImportFailsInsteadOfCrashing() = runBlocking {
        val import = ImportRulesUseCase(FakeRuleRepository(emptyList()))
        assertTrue(import.preview("[".repeat(200_000)).isFailure)
    }

    @Test
    fun protectedInboxStaysCappedAndReadableUnderAFlood() {
        var list = emptyList<ProtectedNotice>()
        repeat(1_000) { i ->
            val notice = buildNotices("sys", "p", "A", "t", "r", listOf(MessageSnapshot(i.toLong() + 1, "s", junk[i % junk.size])), 0).single()
            list = upsertNoticeInList(list, notice).first
        }
        assertEquals(MAX_PROTECTED_NOTICES, list.size)
        assertEquals(MAX_PROTECTED_NOTICES, parseNotices(serializeNotices(list)).size)
    }
}
