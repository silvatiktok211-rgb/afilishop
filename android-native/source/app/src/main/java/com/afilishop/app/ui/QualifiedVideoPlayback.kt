package com.afilishop.app.ui

import com.afilishop.app.data.MIN_VIDEO_VIEW_PLAY_MS

/** Foreground visible playing time. The player listener also calls update on
 * pause/buffer transitions, so buffering and seeks cannot supply watched time. */
class QualifiedVideoPlayback {
    var playedMs: Long = 0
        private set
    private var previousAt: Long? = null
    private var wasEligible = false
    private var sent = false
    fun update(nowMs: Long, playing: Boolean, foreground: Boolean, visible: Boolean): Boolean {
        val delta = previousAt?.let { (nowMs - it).coerceIn(0, 500) } ?: 0
        if (wasEligible) playedMs += delta
        previousAt = nowMs
        wasEligible = playing && foreground && visible
        if (sent || playedMs < MIN_VIDEO_VIEW_PLAY_MS) return false
        sent = true
        return true
    }
}
