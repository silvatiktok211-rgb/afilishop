package com.afilishop.app.media

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.min

enum class CropHandle { MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** Coordinates refer to the upright source image, independently of screen resolution. */
@Serializable
data class PhotoCrop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    init {
        require(listOf(left, top, right, bottom).all { it.isFinite() })
        require(left >= 0f && top >= 0f && right <= 1f && bottom <= 1f && right > left && bottom > top)
    }
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun move(dx: Float, dy: Float): PhotoCrop {
        if (!dx.isFinite() || !dy.isFinite()) return this
        val x = (left + dx).coerceIn(0f, 1f - width)
        val y = (top + dy).coerceIn(0f, 1f - height)
        return PhotoCrop(x, y, (x + width).coerceAtMost(1f), (y + height).coerceAtMost(1f))
    }

    fun drag(handle: CropHandle, dx: Float, dy: Float, normalizedAspect: Float?): PhotoCrop {
        if (!dx.isFinite() || !dy.isFinite()) return this
        if (handle == CropHandle.MOVE) return move(dx, dy)
        val start = handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT
        val upper = handle == CropHandle.TOP_LEFT || handle == CropHandle.TOP_RIGHT
        val anchorX = if (start) right else left
        val anchorY = if (upper) bottom else top
        val availableX = if (start) anchorX else 1f - anchorX
        val availableY = if (upper) anchorY else 1f - anchorY
        var w = (width + if (start) -dx else dx).coerceIn(min(0.04f, availableX), availableX)
        var h = (height + if (upper) -dy else dy).coerceIn(min(0.04f, availableY), availableY)
        if (normalizedAspect != null && normalizedAspect.isFinite() && normalizedAspect > 0f) {
            val desired = if (abs(dx) >= abs(dy * normalizedAspect)) w else h * normalizedAspect
            val limit = min(availableX, availableY * normalizedAspect)
            w = desired.coerceIn(min(0.04f, limit), limit)
            h = w / normalizedAspect
        }
        return PhotoCrop(
            (if (start) anchorX - w else anchorX).coerceIn(0f, 1f),
            (if (upper) anchorY - h else anchorY).coerceIn(0f, 1f),
            (if (start) anchorX else anchorX + w).coerceIn(0f, 1f),
            (if (upper) anchorY else anchorY + h).coerceIn(0f, 1f),
        )
    }

    companion object {
        fun centered(imageAspect: Float, cropAspect: Float): PhotoCrop {
            require(imageAspect > 0f && cropAspect > 0f && imageAspect.isFinite() && cropAspect.isFinite())
            val ratio = cropAspect / imageAspect
            val width = min(1f, ratio)
            val height = min(1f, 1f / ratio)
            return PhotoCrop((1f - width) / 2f, (1f - height) / 2f, (1f + width) / 2f, (1f + height) / 2f)
        }
    }
}

@Serializable
data class PhotoDraft(
    val id: String,
    val sourceUri: String,
    val frameUri: String,
    val crop: PhotoCrop = PhotoCrop(),
    val width: Int = 0,
    val height: Int = 0,
    val sourceMimeType: String? = null,
)
