package com.afilishop.app.ui

/** Pixel translations stay inside the enlarged viewport; controls are never transformed. */
internal data class MediaZoom(
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
) {
    fun transform(factor: Float, panX: Float, panY: Float, width: Int, height: Int): MediaZoom {
        if (!factor.isFinite() || factor <= 0f || !panX.isFinite() || !panY.isFinite()) return this
        val nextScale = (scale * factor).coerceIn(1f, 4f)
        if (nextScale <= 1.01f) return MediaZoom()
        val maxX = width.coerceAtLeast(0) * (nextScale - 1f) / 2f
        val maxY = height.coerceAtLeast(0) * (nextScale - 1f) / 2f
        return MediaZoom(
            nextScale,
            (x + panX).coerceIn(-maxX, maxX),
            (y + panY).coerceIn(-maxY, maxY),
        )
    }
}
