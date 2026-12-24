package com.example.notivib.domain.util

import java.time.LocalDateTime

fun interface NowProvider {
    fun now(): LocalDateTime
}
