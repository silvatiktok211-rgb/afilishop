package com.afilishop.app.media

import java.util.Locale
import kotlin.math.abs

/** Shortcuts only within the current lens's real CameraX zoom range. Pinch keeps the full range. */
internal fun cameraZoomStops(minZoom: Float, maxZoom: Float): List<Float> {
    if (!minZoom.isFinite() || !maxZoom.isFinite() || minZoom <= 0f || maxZoom < minZoom) return emptyList()
    val stops = listOf(0.5f, 1f, 2f, 3f).filter { it in minZoom..maxZoom }.toMutableList()
    if (stops.isEmpty()) stops.add(minZoom)
    // A camera capped at e.g. 1.5× still gets a useful second shortcut.
    if (stops.size == 1 && maxZoom > stops.first()) stops.add(maxZoom.coerceAtMost(3f).coerceAtLeast(minZoom))
    return stops.distinct().sorted()
}

internal fun selectedCameraZoomStop(stops: List<Float>, ratio: Float): Float? =
    stops.minByOrNull { abs(it - ratio) }

internal fun cameraZoomLabel(ratio: Float): String =
    String.format(Locale.ROOT, "%.1f", ratio).removeSuffix(".0") + "×"

/** Budget AAC audio and MP4 overhead; the publish flow still checks the actual 40 MB limit. */
internal fun cameraVideoExportBitrate(durationMs: Long?): Int {
    if (durationMs == null || durationMs <= 0L) return 3_000_000
    val budgetBits = 34L * 1024L * 1024L * 8L
    val videoBudget = (budgetBits.toDouble() * 1_000.0 / durationMs - 256_000.0).toLong()
    return videoBudget.coerceIn(128_000L, 6_000_000L).toInt()
}

internal fun cameraVideoExportShortSide(bitrate: Int): Int = if (bitrate >= 4_000_000) 1080 else 720
