package com.example.notivib.framework.utils

private const val LISTENER_DOWN_THRESHOLD_MILLIS = 60_000L

/**
 * [downSinceElapsed] is the process start until the first disconnect, so a process the system has only just
 * started, whose listener has not bound yet, is not reported.
 */
fun listenerDownTooLong(connected: Boolean, downSinceElapsed: Long, nowElapsed: Long): Boolean =
    !connected && nowElapsed - downSinceElapsed > LISTENER_DOWN_THRESHOLD_MILLIS
