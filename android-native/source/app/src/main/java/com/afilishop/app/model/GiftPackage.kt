package com.afilishop.app.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GiftCanvas(val width: Int, val height: Int)

@Serializable
data class GiftPackage(
    val id: String, val name: String, val priceCoins: Int,
    val durationMs: Long, val type: String, val canvas: GiftCanvas,
    val area: String, val hasAudio: Boolean, val version: Int,
    val animation: String? = null, val lite: String? = null,
    val sha256: Map<String, String> = emptyMap(),
    val peakStartMs: Long? = null, val peakEndMs: Long? = null,
) {
    val small get() = type == "pequeno"
    // Opt-in via canonical filename; legacy authored-alpha gifts stay unchanged.
    val cinematicVideo get() = animation == "gift.mp4"
    val heightFractionCinematic get() = .65f
    val peakStart get() = peakStartMs ?: durationMs / 4
    val peakEnd get() = peakEndMs ?: durationMs * 3 / 4
    val heightFraction get() = when {
        type == "grande" -> .55f
        type == "premium" && area == "tela_inteira" -> 1f
        else -> .40f
    }
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(raw: String): GiftPackage = json.decodeFromString<GiftPackage>(raw).also {
            require(it.id.matches(Regex("[A-Za-z0-9_-]{1,100}")))
            require(it.name.isNotBlank() && it.name.length <= 100 && it.priceCoins >= 0)
            require(it.version > 0 && it.durationMs in 300L..30000L)
            require(it.canvas.width in 1..2160 && it.canvas.height in 1..2160)
            require(it.type in setOf("pequeno", "medio", "grande", "premium"))
            require(it.area in setOf("inferior", "centro", "tela_inteira"))
            require(it.type != "grande" || it.area == "inferior")
            require(it.area != "tela_inteira" || it.type == "premium")
            require(it.animation in setOf("gift.vap.mp4", "gift.svga", "gift.mp4") || (it.small && it.animation == null))
            require(it.lite == null || it.lite in setOf("gift_lite.vap.mp4", "gift_lite.svga", "gift_lite.mp4"))
            require(it.lite == null || it.animation != null)
            if (it.cinematicVideo) {
                require(it.type in setOf("grande", "premium") && it.area == "inferior")
                require(it.durationMs in 1000L..15000L)
                require(it.canvas.width in 360..1920 && it.canvas.height in 360..1920)
                require(it.lite == null || it.lite == "gift_lite.mp4")
                require(it.sha256.isNotEmpty()) { "Cinematic gifts require checksums" }
            } else require(it.lite != "gift_lite.mp4")
            require(it.peakStart in 0 until it.durationMs && it.peakEnd in (it.peakStart + 1)..it.durationMs)
            val allowedFiles = setOfNotNull("icon.png", it.animation, it.lite)
            require(it.sha256.all { (name, hash) -> name in allowedFiles && hash.matches(Regex("[0-9a-fA-F]{64}")) })
            // New manifests should include all hashes; older ones remain readable.
            require(it.sha256.isEmpty() || it.sha256.keys == allowedFiles)
        }
    }
}

/** Keep the current item stable: repeats update only the banner, never the player key. */
fun enqueueLiveGift(queue: List<LiveEffect>, incoming: LiveEffect): List<LiveEffect> {
    val match = queue.indexOfFirst {
        !it.welcome && !incoming.welcome && it.giftId != null &&
            it.giftId == incoming.giftId && it.senderId == incoming.senderId
    }
    if (match >= 0) return queue.mapIndexed { i, item ->
        if (i != match) item else item.copy(quantity = (item.quantity.toLong() + incoming.quantity).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }
    if (queue.isEmpty()) return listOf(incoming)
    return listOf(queue.first()) + (queue.drop(1) + incoming)
        .sortedByDescending { it.priceCoins }.take(8)
}
