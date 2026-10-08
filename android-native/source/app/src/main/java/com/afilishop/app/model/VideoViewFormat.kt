package com.afilishop.app.model

import java.math.BigDecimal
import java.math.RoundingMode

/** Shared, locale-independent display for official 64-bit counters. */
fun formatVideoViews(count: Long): String {
    val safe = count.coerceAtLeast(0)
    if (safe < 1_000) return safe.toString()
    val divisors = listOf(1_000L, 1_000_000L, 1_000_000_000L)
    val suffixes = listOf("K", "M", "B")
    var index = if (safe >= divisors[2]) 2 else if (safe >= divisors[1]) 1 else 0
    fun scaled() = BigDecimal.valueOf(safe).divide(BigDecimal.valueOf(divisors[index]), 1, RoundingMode.HALF_UP)
    var value = scaled()
    if (value >= BigDecimal.valueOf(1_000) && index < 2) { index++; value = scaled() }
    return value.stripTrailingZeros().toPlainString() + suffixes[index]
}
