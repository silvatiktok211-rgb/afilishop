package com.afilishop.app.data

internal class RefreshPolicy(
    private val ttlMillis: Long,
    private val nowMillis: () -> Long,
) {
    private var lastSuccessAt = Long.MIN_VALUE

    fun shouldRefresh(hasContent: Boolean, force: Boolean = false): Boolean {
        if (force || !hasContent || lastSuccessAt == Long.MIN_VALUE) return true
        val age = nowMillis() - lastSuccessAt
        return age < 0 || age >= ttlMillis
    }

    fun invalidate() {
        lastSuccessAt = Long.MIN_VALUE
    }

    fun markSuccess() {
        lastSuccessAt = nowMillis()
    }
}