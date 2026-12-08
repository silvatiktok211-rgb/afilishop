package com.afilishop.app.ui.screens

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VideoPublicationLabelTest {
    private val now = Instant.parse("2026-12-08T18:00:00Z")
    private val zone = ZoneId.of("America/Sao_Paulo")
    private fun label(value: String?) = videoPublicationLabel(value, now, zone)

    @Test fun hidesRecentFutureAndInvalidDates() {
        assertNull(label(null))
        assertNull(label("invalid"))
        assertNull(label("2026-12-08T17:59:50Z"))
        assertNull(label("2026-12-08T17:55:00Z"))
        assertNull(label("2026-12-07T18:00:01Z"))
        assertNull(label("2026-12-09T18:00:00Z"))
    }

    @Test fun showsRelativeDays() {
        assertEquals("há 1 dia", label("2026-12-07T18:00:00Z"))
        assertEquals("há 3 dias", label("2026-12-05T15:00:00-03:00"))
        assertEquals("há 4 dias", label("2026-12-04T18:00:00Z"))
        assertEquals("há 6 dias", label("2026-12-02T18:00:00Z"))
    }

    @Test fun showsLocalCalendarDateForOlderPosts() {
        assertEquals("01/12", label("2026-12-01T18:00:00Z"))
        assertEquals("30/11", label("2026-12-01T01:00:00Z"))
        assertEquals("31/12/2025", label("2026-01-01T01:00:00Z"))
    }
}
