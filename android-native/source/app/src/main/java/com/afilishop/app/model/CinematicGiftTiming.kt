package com.afilishop.app.model

/** Playback-relative fade; decoding/buffering time never consumes the visible gift. */
internal fun cinematicGiftOpacity(positionMs: Long, durationMs: Long): Float {
    val duration = durationMs.coerceAtLeast(1)
    val edge = minOf(300L, duration / 4).coerceAtLeast(1)
    val t = minOf(positionMs.coerceAtLeast(0).toFloat() / edge,
        (duration - positionMs).coerceAtLeast(0).toFloat() / edge).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
