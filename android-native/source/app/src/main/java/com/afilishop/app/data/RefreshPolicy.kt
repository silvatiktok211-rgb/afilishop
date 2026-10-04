package com.afilishop.app.data

internal class RefreshPolicy(
    private val ttlMillis: Long,
    private val nowMillis: () -> Long,
) {
    private var lastSuccessAt = Long.MIN_VALUE

    fun shouldRefresh(hasContent: Boolean, force: Boolean = false): Boolean {
        if (force || !hasContent || lastSuccessAt == Long.MIN_VALUE) return true
        return nowMillis() - lastSuccessAt >= ttlMillis
    }

    fun markSuccess() {
        lastSuccessAt = nowMillis()
    }
}