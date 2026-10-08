package com.afilishop.app.media

import kotlin.math.min
import kotlin.math.roundToInt

/** Size of the upright crop. No padding, backdrop, upscaling or forced 9:16 crop
 * is baked into the JPEG. The preview fits it inside a preferred 9:16 viewport. */
data class PhotoSize(val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) }
    val aspectRatio: Float get() = width.toFloat() / height
}

internal fun fittedPhotoSize(width: Int, height: Int, maxWidth: Int = 1080, maxHeight: Int = 1920): PhotoSize {
    require(width > 0 && height > 0 && maxWidth > 0 && maxHeight > 0)
    val scale = min(1.0, min(maxWidth.toDouble() / width, maxHeight.toDouble() / height))
    return PhotoSize(
        (width * scale).roundToInt().coerceIn(1, maxWidth),
        (height * scale).roundToInt().coerceIn(1, maxHeight),
    )
}

/** The input order is the picker order. Deduplication keeps the first occurrence
 * and appending never reshuffles existing draft pages. */
internal fun orderedNewPhotoSources(existing: List<PhotoDraft>, incoming: List<String>, limit: Int): List<String> {
    val known = existing.mapTo(mutableSetOf()) { it.sourceUri }
    val added = incoming.filter { known.add(it) }
    require(existing.size + added.size <= limit) { "Você pode publicar até $limit fotos." }
    return added
}

/** Move by identity rather than a stale pager index, including rapid edits. */
internal fun List<PhotoDraft>.movePhoto(id: String, offset: Int): List<PhotoDraft> {
    if (offset != -1 && offset != 1) return this
    val from = indexOfFirst { it.id == id }
    val to = from + offset
    if (from !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}
