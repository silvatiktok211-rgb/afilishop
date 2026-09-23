package com.afilishop.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaZoomTest {
    @Test fun pinchAndPanCannotExposeAreaOutsideTheViewport() {
        val zoom = MediaZoom().transform(2f, 9_000f, -9_000f, 400, 800)
        assertEquals(MediaZoom(2f, 200f, -400f), zoom)
    }

    @Test fun reducingZoomClampsThePreviousPanToTheNewBounds() {
        val zoom = MediaZoom(4f, 600f, -1_200f).transform(0.5f, 0f, 0f, 400, 800)
        assertEquals(MediaZoom(2f, 200f, -400f), zoom)
    }

    @Test fun returningToOriginalSizeAlsoCentersTheImage() {
        assertEquals(MediaZoom(), MediaZoom(2f, 150f, 300f).transform(0.1f, 40f, 40f, 400, 800))
    }

    @Test fun excessiveAndInvalidGesturesStayBounded() {
        val zoom = MediaZoom().transform(20f, 0f, 0f, 400, 800)
        assertEquals(4f, zoom.scale, 0f)
        assertEquals(zoom, zoom.transform(Float.NaN, 0f, 0f, 400, 800))
        assertEquals(zoom, zoom.transform(0f, 0f, 0f, 400, 800))
        assertEquals(zoom, zoom.transform(2f, Float.POSITIVE_INFINITY, 0f, 400, 800))
    }

    @Test fun resizedViewportReclampsThePan() {
        val zoom = MediaZoom(2f, 200f, 400f).transform(1f, 0f, 0f, 200, 400)
        assertEquals(MediaZoom(2f, 100f, 200f), zoom)
    }
}
