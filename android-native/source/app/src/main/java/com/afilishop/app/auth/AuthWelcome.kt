package com.afilishop.app.auth

import java.security.MessageDigest
import java.util.Locale
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Presentation hint only; never authorizes access or checks remote account existence. */
internal data class AuthWelcomeHistory(
    val hasCompletedSignIn: Boolean = false,
    val accountFingerprints: Set<String> = emptySet(),
) {
    fun isReturning(email: String): Boolean = if (email.isBlank()) hasCompletedSignIn
        else authAccountFingerprint(email) in accountFingerprints
}

internal fun authAccountFingerprint(email: String): String = MessageDigest.getInstance("SHA-256")
    .digest(email.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it.toInt() and 0xff) }

internal fun authBirthDateInput(raw: String): String = buildString {
    raw.filter(Char::isDigit).take(8).forEachIndexed { i, ch ->
        if (i == 2 || i == 4) append('/')
        append(ch)
    }
}

internal fun authBirthDateIso(display: String): String? = runCatching {
    LocalDate.parse(display, DateTimeFormatter.ofPattern("dd/MM/uuuu")
        .withResolverStyle(ResolverStyle.STRICT)).toString()
}.getOrNull()
