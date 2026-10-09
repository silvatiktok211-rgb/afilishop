package com.afilishop.app.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Presentation is always DD/MM/AAAA; ISO is used only at the API boundary. */
fun formatAgeBirthDateInput(raw: String): String = buildString {
    raw.filter { it in '0'..'9' }.take(8).forEachIndexed { index, digit ->
        if (index == 2 || index == 4) append('/')
        append(digit)
    }
}

fun ageBirthDateForSubmission(display: String): String? {
    if (!Regex("[0-9]{2}/[0-9]{2}/[0-9]{4}").matches(display)) return null
    return runCatching {
        LocalDate.parse(display, DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)).toString()
    }.getOrNull()
}
