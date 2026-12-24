package com.example.notivib.framework.utils

/**
 * Pure helper for combining notification text fragments pulled from various notification
 * styles (plain, BigText, InboxStyle, MessagingStyle, etc.) into a single string that can be
 * scanned for keywords.
 *
 * Deliberately free of any Android types so it can be unit tested without Robolectric.
 */
object NotificationTextExtractor {

    private const val ELLIPSIS = "…"

    /**
     * Combines [fragments] into a single space-separated string, trimming blanks and dropping
     * fragments already contained in another (e.g. the same line appearing in both EXTRA_TEXT and
     * EXTRA_TEXT_LINES) while preserving the original order of first appearance.
     */
    fun combine(fragments: List<String?>): String {
        val cleaned = fragments.map { repairCut(it?.trim().orEmpty()) }.filter { it.isNotEmpty() }
        val cores = cleaned.map { it.removeSuffix(ELLIPSIS) }
        val kept = cleaned.filterIndexed { i, fragment ->
            val core = cores[i]
            cleaned.indices.none { j ->
                j != i && when {
                    cores[j].length > core.length -> cores[j].contains(core)
                    cores[j] == core -> {
                        val iTruncated = fragment != core
                        val jTruncated = cleaned[j] != core
                        if (iTruncated != jTruncated) iTruncated else j < i
                    }
                    else -> false
                }
            }
        }
        return kept.joinToString(" ")
    }

    /** A source can cut text inside a surrogate pair, which would render as U+FFFD. */
    private fun repairCut(text: String): String {
        if (text.isEmpty()) return text
        val last = text.last()
        if (last != '\uFFFD' && !Character.isHighSurrogate(last)) return text
        return text.dropLast(1).trimEnd() + ELLIPSIS
    }
}
