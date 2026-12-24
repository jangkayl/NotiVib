package com.example.notivib.framework.utils

data class MessageSnapshot(val time: Long, val sender: String, val body: String)

/**
 * What [current] added after [previous]. Windows roll, so the longest run where the end of [previous]
 * equals the start of [current] is "already seen"; everything after it is new. That keeps a repeated
 * identical message new, which a set or multiset diff would drop. With no overlap, leading items that
 * were in [previous] (an edited last message) are skipped, but nothing after the first unseen item is.
 */
private fun <T> appendedSince(previous: List<T>, current: List<T>): List<T> {
    for (k in minOf(previous.size, current.size) downTo 1) {
        if ((0 until k).all { previous[previous.size - k + it] == current[it] }) return current.drop(k)
    }
    val seen = previous.toHashSet()
    return current.dropWhile { it in seen }
}

/**
 * Messages in [current] that were not in [previous]. With no [previous] snapshot (first sight of the
 * notification) the newest message is always included, plus any newer than [lastProcessedAt]; that covers
 * late delivery and sender clocks that run behind.
 */
fun newMessages(previous: List<MessageSnapshot>?, current: List<MessageSnapshot>, lastProcessedAt: Long): List<MessageSnapshot> {
    if (current.isEmpty()) return emptyList()
    if (previous != null) return appendedSince(previous, current)
    var newest = 0
    current.forEachIndexed { index, message -> if (message.time >= current[newest].time) newest = index }
    return current.filterIndexed { index, message -> index == newest || message.time > lastProcessedAt }
}

/** Inbox lines have no timestamps, so a first sight treats every line as new. */
fun newLines(previous: List<String>?, current: List<String>): List<String> =
    if (previous == null) current else appendedSince(previous, current)

/**
 * Remembers notifications whose handling failed so the persisted "last processed" time never moves past them
 * and they stay catchable on the next reconnect.
 */
class ProcessedCursor {
    private val failed = HashMap<String, Long>()

    @Synchronized
    fun fail(key: String, postTime: Long) {
        failed[key] = postTime
    }

    @Synchronized
    fun clear(key: String) {
        failed.remove(key)
    }

    /** The newest time that may be recorded as processed when a notification posted at [postTime] was handled. */
    @Synchronized
    fun limit(postTime: Long): Long = failed.values.minOrNull()?.let { minOf(postTime, it - 1) } ?: postTime
}

data class NoiseSignals(
    val ongoing: Boolean = false,
    val foregroundService: Boolean = false,
    val progress: Boolean = false,
    val media: Boolean = false,
    val category: String? = null,
    val groupSummaryWithChild: Boolean = false
)

private val NOISE_CATEGORIES = setOf("transport", "progress", "service")

/** Notifications that are status, not messages: intercept-all rules must not act on them. */
fun NoiseSignals.isNoise(): Boolean =
    ongoing || foregroundService || progress || media || groupSummaryWithChild || category in NOISE_CATEGORIES

class NotificationInput(
    val key: String,
    val packageName: String,
    val postTime: Long,
    /** Title shown for the notice: EXTRA_TITLE, else the conversation title. */
    val title: String,
    val conversationTitle: String,
    val subText: String,
    val text: String,
    val bigText: String,
    /** Null when the notification is not MessagingStyle. */
    val messages: List<MessageSnapshot>?,
    /** Null when the notification has no inbox lines. */
    val inboxLines: List<String>?,
    val isNoise: Boolean,
    /** FLAG_ONLY_ALERT_ONCE: the app says an identical repost is an update, not a new alert. */
    val onlyAlertOnce: Boolean = false,
    /** A status notification whose changed text can be an alert, unlike progress, media or a group summary. */
    val rereadNoise: Boolean = true
)

class ProcessingPlan(
    val title: String,
    /** What rules are matched against: conversation title, sub text, EXTRA_TEXT and only the new messages. */
    val searchText: String,
    /** One entry per new message; each becomes its own protected notice. */
    val units: List<MessageSnapshot>,
    val isNoise: Boolean,
    /** What each message is matched against on its own; index i belongs to units[i] when i is within units. */
    val segments: List<String>
)

/**
 * Remembers what each notification key already showed so a repost or a chat update is only
 * evaluated for what is actually new. State is in memory; a restart falls back to first-sight rules.
 */
class NotificationTracker(private val maxKeys: Int = 500) {

    private class State(
        var messages: List<MessageSnapshot>?,
        var inbox: List<String>?,
        var fingerprint: String?,
        var postTime: Long,
        var noiseText: String?
    )

    private val states = object : LinkedHashMap<String, State>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, State>?): Boolean = size > maxKeys
    }

    /** Null means there is nothing new to evaluate. */
    @Synchronized
    fun plan(input: NotificationInput, lastProcessedAt: Long): ProcessingPlan? {
        val state = states[input.key]
        // Digits are left out so that timers and counters do not read as new text.
        val noiseText = if (!input.isNoise) null else {
            val parts = listOf(input.title, input.conversationTitle, input.subText, input.text, input.bigText) +
                input.messages.orEmpty().map { it.body } + input.inboxLines.orEmpty()
            parts.joinToString("\u0000").filterNot { it.isDigit() }
        }
        val seenNoise = state?.noiseText
        if (input.isNoise && seenNoise != null && (!input.rereadNoise || seenNoise == noiseText)) return null

        var fingerprint: String? = null
        val units: List<MessageSnapshot> = when {
            input.messages != null -> newMessages(state?.messages, input.messages, lastProcessedAt)
            input.inboxLines != null ->
                newLines(state?.inbox, input.inboxLines).map { MessageSnapshot(input.postTime, "", it) }
            else -> {
                val body = NotificationTextExtractor.combine(listOf(input.text, input.bigText))
                fingerprint = listOf(input.title, input.conversationTitle, input.subText, body).joinToString("\u0000")
                // Same text with a later post time is a new alert (a second code, a second transfer); only an
                // identical post, or an app that flags updates as only-alert-once, is a repost.
                val repost = state != null && state.fingerprint == fingerprint && (input.onlyAlertOnce || state.postTime == input.postTime)
                if (repost) emptyList()
                else listOf(MessageSnapshot(input.postTime, "", body))
            }
        }

        val updated = state ?: State(null, null, null, 0L, null).also { states[input.key] = it }
        // A noise pass must not make the same content look already seen once it stops being noise.
        if (!input.isNoise) {
            updated.messages = input.messages
            updated.inbox = input.inboxLines
            updated.fingerprint = fingerprint
            updated.postTime = input.postTime
        }
        updated.noiseText = noiseText

        if (units.isEmpty()) return null

        val lines = units.map { "${it.sender} ${it.body}".trim() }
        val context = listOf(input.conversationTitle, input.subText)
        val searchText = NotificationTextExtractor.combine(context + input.text + lines)
        val segments = if (units.size < 2) {
            listOf(searchText)
        } else {
            // EXTRA_TEXT usually repeats one of the messages; it gets its own segment only when it does not.
            val extra = input.text.trim().takeIf { text -> text.isNotEmpty() && units.none { text in it.body } }
            (lines + listOfNotNull(extra)).map { NotificationTextExtractor.combine(context + it) }
        }
        return ProcessingPlan(input.title, searchText, units, input.isNoise, segments)
    }

    /** Call when the notification is removed, or when processing failed so the next post is treated as new. */
    @Synchronized
    fun forget(key: String) {
        states.remove(key)
    }
}
