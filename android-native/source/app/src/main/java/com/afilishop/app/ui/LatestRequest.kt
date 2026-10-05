package com.afilishop.app.ui

/** Cancellation and this revision guard prevent old searches/filters from updating the screen. */
internal class LatestRequest {
    private var revision = 0L
    @Synchronized fun begin(): Long = ++revision
    @Synchronized fun isCurrent(request: Long): Boolean = request == revision
}
