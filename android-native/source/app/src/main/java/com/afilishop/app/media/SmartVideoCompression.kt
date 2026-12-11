package com.afilishop.app.media

/** HD-first encoding budget. Never trade resolution for a smaller upload. */
internal object SmartVideoCompression {
    const val MAX_BYTES = 40L * 1024 * 1024
    const val MAX_SHORT_SIDE = 720
    const val MAX_LONG_SIDE = 1280
    private const val TARGET_BYTES = 37L * 1024 * 1024
    private const val AUDIO_AND_OVERHEAD_BPS = 256_000
    data class Plan(val shortSide: Int, val bitrate: Int, val minimumBitrate: Int = 0)

    fun cappedShortSide(width: Int, height: Int): Int {
        require(width > 0 && height > 0)
        val short = minOf(width, height)
        val scale = minOf(1.0, MAX_SHORT_SIDE.toDouble() / short,
            MAX_LONG_SIDE.toDouble() / maxOf(width, height))
        return (short * scale).toInt().coerceAtLeast(2)
    }

    fun plan(durationMs: Long?, sourceShortSide: Int?, fps: Float?, complexity: Double): Plan {
        val side = minOf(MAX_SHORT_SIDE, sourceShortSide?.takeIf { it > 0 } ?: MAX_SHORT_SIDE)
        val detail = if (complexity.isFinite()) complexity.coerceIn(0.0, 1.0) else 0.5
        val frameFactor = if (fps != null && fps.isFinite() && fps > 40f) 1.35 else 1.0
        val scale = (side / 720.0).let { it * it }
        val floor = (2_500_000 * scale * frameFactor).toInt().coerceAtLeast(160_000)
        val desired = ((3_500_000 + 1_500_000 * detail) * scale * frameFactor)
            .toInt().coerceIn(floor, 7_000_000)
        val budget = if (durationMs != null && durationMs > 0) {
            (TARGET_BYTES * 8.0 * 1000 / durationMs - AUDIO_AND_OVERHEAD_BPS)
                .coerceAtLeast(0.0).toInt()
        } else desired
        require(budget >= floor) { "Este vídeo é longo demais para manter a qualidade HD em 40 MB. Escolha um vídeo mais curto." }
        return Plan(side, minOf(budget, desired), floor)
    }

    /** Retry from source; never reduce resolution or go below the quality floor. */
    fun retry(previous: Plan, measuredBytes: Long): Plan {
        val ratio = (TARGET_BYTES.toDouble() / measuredBytes.coerceAtLeast(1)).coerceIn(0.15, 0.95)
        val bitrate = (previous.bitrate * ratio).toInt()
        require(bitrate >= previous.minimumBitrate && bitrate >= 160_000) {
            "Não foi possível manter a qualidade do vídeo dentro de 40 MB. Escolha um vídeo mais curto."
        }
        return previous.copy(bitrate = bitrate)
    }
}
