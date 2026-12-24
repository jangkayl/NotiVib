package com.example.notivib.domain.util

import java.text.Normalizer
import java.util.Locale

private val INVISIBLE = Regex("\\p{Cf}")
private val WHITESPACE = Regex("[\\s\\p{Z}]+")
private val CURLY_SINGLE = Regex("[\u2018\u2019\u02BC]")
private val CURLY_DOUBLE = Regex("[\u201C\u201D]")

/**
 * NFKC folds look-alike forms (e.g. mathematical-bold letters) to plain text. Invisible characters are
 * dropped, any run of whitespace or line breaks becomes one space, and curly quotes become straight,
 * so a keyword typed on a phone matches what another app sent. For comparison only.
 */
fun normalizeForMatch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC)
        .replace(INVISIBLE, "")
        .replace(WHITESPACE, " ")
        .replace(CURLY_SINGLE, "'")
        .replace(CURLY_DOUBLE, "\"")
        .lowercase(Locale.ROOT)

/**
 * Both arguments must already be passed through [normalizeForMatch].
 * With [wholeWord], a match must start and end at a text edge or next to a character
 * that is not a letter or digit, so "#channel" still matches as a word.
 */
fun containsKeyword(haystack: String, keyword: String, wholeWord: Boolean): Boolean {
    if (keyword.isEmpty()) return false
    var from = haystack.indexOf(keyword)
    while (from >= 0) {
        if (!wholeWord) return true
        val end = from + keyword.length
        val startsOnBoundary = from == 0 || !Character.isLetterOrDigit(haystack.codePointBefore(from))
        val endsOnBoundary = end == haystack.length || !Character.isLetterOrDigit(haystack.codePointAt(end))
        if (startsOnBoundary && endsOnBoundary) return true
        from = haystack.indexOf(keyword, from + 1)
    }
    return false
}
