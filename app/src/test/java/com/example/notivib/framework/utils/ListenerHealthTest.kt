package com.example.notivib.framework.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenerHealthTest {

    @Test
    fun connectedListener_neverWarns() {
        assertFalse(listenerDownTooLong(connected = true, downSinceElapsed = 0L, nowElapsed = 10 * 60_000L))
    }

    @Test
    fun recentlyDownOrFreshProcess_doesNotWarn() {
        assertFalse(listenerDownTooLong(connected = false, downSinceElapsed = 100_000L, nowElapsed = 130_000L))
        assertFalse(listenerDownTooLong(connected = false, downSinceElapsed = 100_000L, nowElapsed = 160_000L))
    }

    @Test
    fun downOverAMinute_warns() {
        assertTrue(listenerDownTooLong(connected = false, downSinceElapsed = 100_000L, nowElapsed = 160_001L))
    }
}
