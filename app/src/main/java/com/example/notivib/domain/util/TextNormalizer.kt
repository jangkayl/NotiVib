package com.example.notivib.domain.util

import java.text.Normalizer
import java.util.Locale

/** NFKC folds look-alike forms (e.g. mathematical-bold letters) to plain text. For comparison only. */
fun normalizeForMatch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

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
