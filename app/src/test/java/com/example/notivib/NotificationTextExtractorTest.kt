package com.example.notivib

import com.example.notivib.framework.utils.NotificationTextExtractor
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationTextExtractorTest {

    @Test
    fun `combine joins non-blank fragments with spaces`() {
        val result = NotificationTextExtractor.combine(listOf("Hello", "World"))
        assertEquals("Hello World", result)
    }

    @Test
    fun `combine skips blank and null fragments`() {
        val result = NotificationTextExtractor.combine(listOf("", null, "  ", "Slack message"))
        assertEquals("Slack message", result)
    }

    @Test
    fun `combine drops exact duplicate fragments while preserving order`() {
        val result = NotificationTextExtractor.combine(
            listOf("New message", "New message", "from Alice")
        )
        assertEquals("New message from Alice", result)
    }

    @Test
    fun `combine trims surrounding whitespace on each fragment`() {
        val result = NotificationTextExtractor.combine(listOf("  padded  ", "text"))
        assertEquals("padded text", result)
    }

    @Test
    fun `combine returns empty string when all fragments are blank`() {
        val result = NotificationTextExtractor.combine(listOf("", null, "   "))
        assertEquals("", result)
    }

    @Test
    fun `combine drops a fragment already contained in another`() {
        val result = NotificationTextExtractor.combine(listOf("urgent", "Alice urgent please", "urgent"))
        assertEquals("Alice urgent please", result)
    }

    @Test
    fun `combine repairs text cut inside a surrogate pair`() {
        val cut = "Hello " + "\uD83D"
        assertEquals("Hello…", NotificationTextExtractor.combine(listOf(cut)))
        assertEquals("Hello…", NotificationTextExtractor.combine(listOf("Hello \uFFFD")))
    }

    @Test
    fun `combine keeps the complete text over a truncated copy`() {
        val result = NotificationTextExtractor.combine(listOf("Hello wor…", "Hello world"))
        assertEquals("Hello world", result)
        assertEquals("Hello world", NotificationTextExtractor.combine(listOf("Hello world", "Hello wor…")))
    }

    @Test
    fun `combine keeps unrelated fragments in order`() {
        assertEquals("b a c", NotificationTextExtractor.combine(listOf("b", "a", "c")))
    }
}
