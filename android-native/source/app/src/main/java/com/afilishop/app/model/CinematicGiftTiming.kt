package com.afilishop.app.model

/** Playback-relative fade; decoding/buffering time never consumes the visible gift. */
internal fun cinematicGiftOpacity(positionMs: Long, durationMs: Long): Float {
    val duration = durationMs.coerceAtLeast(1)
    val edge = minOf(300L, duration / 4).coerceAtLeast(1)
    val t = minOf(positionMs.coerceAtLeast(0).toFloat() / edge,
        (duration - positionMs).coerceAtLeast(0).toFloat() / edge).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// Scale to the full lower viewport. Crop equally at left and right only.
internal fun cinematicScaleX(viewportWidth: Int, viewportHeight: Int, aspect: Float): Float =
    if (viewportWidth <= 0 || viewportHeight <= 0) 1f
    else maxOf(1f, viewportHeight * aspect / viewportWidth)

internal fun cinematicStalled(nowMs: Long, lastProgressMs: Long, rendered: Boolean): Boolean =
    nowMs - lastProgressMs >= (if (rendered) 12_000L else 20_000L)
