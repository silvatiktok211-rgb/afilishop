package com.afilishop.app.media

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCropTest {
    @Test fun verticalPresetKeepsItsRatioInsideALandscapeOriginal() {
        val originalAspect = 4f / 3f
        val crop = PhotoCrop.centered(originalAspect, 9f / 16f)
        assertEquals(9f / 16f, crop.width * originalAspect / crop.height, 0.0001f)
        assertEquals(1f, crop.height, 0.0001f)
        assertEquals(0.5f, (crop.left + crop.right) / 2f, 0.0001f)
    }

    @Test fun movingOutsideTheImagePreservesCropSize() {
        val moved = PhotoCrop(0.2f, 0.1f, 0.8f, 0.6f).move(30f, -30f)
        assertEquals(0.6f, moved.width, 0.0001f)
        assertEquals(0.5f, moved.height, 0.0001f)
        assertEquals(1f, moved.right, 0.0001f)
        assertEquals(0f, moved.top, 0.0001f)
    }

    @Test fun presetCornersCannotChangeAspectOrEscapeTheOriginal() {
        for (handle in CropHandle.entries.filter { it != CropHandle.MOVE }) {
            val crop = PhotoCrop.centered(1f, 4f / 5f).drag(handle, 40f, -40f, 4f / 5f)
            assertEquals(4f / 5f, crop.width / crop.height, 0.0001f)
            assertTrue(crop.left >= 0f && crop.top >= 0f && crop.right <= 1f && crop.bottom <= 1f)
        }
    }

    @Test fun freeCropNeverFlipsWhenACornerCrossesItsOppositeCorner() {
        val crop = PhotoCrop().drag(CropHandle.TOP_LEFT, 2f, 2f, null)
        assertTrue(crop.width > 0f && crop.height > 0f)
        assertEquals(1f, crop.right, 0f)
        assertEquals(1f, crop.bottom, 0f)
    }

    @Test fun repeatedMixedGesturesRemainInsideTheOriginal() {
        val random = Random(17)
        var crop = PhotoCrop()
        repeat(2_000) {
            crop = crop.drag(CropHandle.entries[random.nextInt(CropHandle.entries.size)],
                random.nextFloat() * 2f - 1f, random.nextFloat() * 2f - 1f, null)
            assertTrue(crop.left >= 0f && crop.top >= 0f && crop.right <= 1f && crop.bottom <= 1f)
            assertTrue(crop.width > 0f && crop.height > 0f)
        }
    }

    @Test fun invalidGestureDoesNotDestroyTheCrop() {
        val crop = PhotoCrop(0.1f, 0.1f, 0.9f, 0.9f)
        assertEquals(crop, crop.move(Float.NaN, 0f))
        assertEquals(crop, crop.drag(CropHandle.BOTTOM_RIGHT, 0f, Float.POSITIVE_INFINITY, null))
    }
}
