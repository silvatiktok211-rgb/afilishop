package com.afilishop.app.model

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoViewFormatTest {
    @Test
    fun displaysThousandsMillionsAndBillions() {
        assertEquals("1.2K", formatVideoViews(1_200))
        assertEquals("15.4K", formatVideoViews(15_400))
        assertEquals("1.2M", formatVideoViews(1_200_000))
        assertEquals("3.5B", formatVideoViews(3_500_000_000))
    }

    @Test
    fun preservesSmallNumbersAndCarriesRoundedSuffixes() {
        assertEquals("0", formatVideoViews(-1))
        assertEquals("0", formatVideoViews(0))
        assertEquals("999", formatVideoViews(999))
        assertEquals("1K", formatVideoViews(1_000))
        assertEquals("1M", formatVideoViews(999_950))
        assertEquals("1B", formatVideoViews(999_950_000))
    }

    @Test
    fun formattingDoesNotDependOnDeviceLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale("pt", "BR"))
            assertEquals("15.4K", formatVideoViews(15_400))
        } finally { Locale.setDefault(original) }
    }
}
