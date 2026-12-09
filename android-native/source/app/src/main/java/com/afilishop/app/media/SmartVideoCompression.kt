package com.afilishop.app.media

/** Conservative, per-video encoding budget. All sizes are binary bytes. */
internal object SmartVideoCompression {
    const val MAX_BYTES = 40L * 1024 * 1024
    private const val TARGET_BYTES = 34L * 1024 * 1024
    private const val AUDIO_AND_OVERHEAD_BPS = 256_000
    data class Plan(val shortSide: Int, val bitrate: Int)

    fun plan(durationMs: Long?, sourceShortSide: Int?, fps: Float?, complexity: Double): Plan {
        val source = sourceShortSide?.takeIf { it > 0 } ?: 720
        val detail = if (complexity.isFinite()) complexity.coerceIn(0.0, 1.0) else 0.5
        val frameFactor = if (fps != null && fps.isFinite() && fps > 40f) 1.35 else 1.0
        val budget = if (durationMs != null && durationMs > 0) {
            (TARGET_BYTES * 8.0 * 1000 / durationMs - AUDIO_AND_OVERHEAD_BPS)
                .coerceIn(96_000.0, 6_000_000.0).toInt()
        } else 2_000_000
        val ladder = listOf(1080 to 4_500_000, 720 to 2_200_000, 540 to 1_200_000,
            480 to 800_000, 360 to 450_000)
        val candidates = ladder.map { (side, nominal) ->
            val actual = minOf(side, source)
            val scale = actual.toDouble() / side
            val desired = (nominal * scale * scale * (0.65 + 0.7 * detail) * frameFactor)
                .coerceIn(96_000.0, 6_000_000.0).toInt()
            Plan(actual, minOf(budget, desired)) to desired
        }.distinctBy { it.first.shortSide }
        return candidates.firstOrNull { (p, desired) -> p.bitrate >= desired * 0.8 }?.first
            ?: candidates.last().first
    }

    /** Re-encode from the original, not from the already compressed file. */
    fun retry(previous: Plan, measuredBytes: Long): Plan {
        val ratio = (TARGET_BYTES.toDouble() / measuredBytes.coerceAtLeast(1))
            .coerceIn(0.15, 0.85)
        val bitrate = (previous.bitrate * ratio).toInt().coerceAtLeast(96_000)
        val cap = when {
            bitrate >= 3_500_000 -> 1080
            bitrate >= 1_400_000 -> 720
            bitrate >= 800_000 -> 540
            bitrate >= 450_000 -> 480
            else -> 360
        }
        return Plan(minOf(previous.shortSide, cap), bitrate)
    }
}
