package com.afilishop.app.ui.screens

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun videoPublicationLabel(
    createdAt: String?,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): String? {
    val published = createdAt?.takeIf { it.isNotBlank() }?.let { raw ->
        runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
    } ?: return null
    val age = Duration.between(published, now)
    if (age.isNegative || age < Duration.ofDays(1)) return null

    val days = age.toDays()
    if (days == 1L) return "há 1 dia"
    if (days < 7L) return "há $days dias"

    val localDate = published.atZone(zone)
    val pattern = if (localDate.year == now.atZone(zone).year) "dd/MM" else "dd/MM/yyyy"
    return DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag("pt-BR")).format(localDate)
}
