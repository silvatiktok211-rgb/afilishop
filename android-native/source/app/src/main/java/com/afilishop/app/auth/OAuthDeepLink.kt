package com.afilishop.app.auth

import java.net.URI
import java.net.URLDecoder

/**
 * Leitor de parâmetros usado somente por links de recuperação de senha.
 *
 * O login Google é nativo e não depende de site, callback ou deep link.
 */
internal object OAuthDeepLink {
    fun parameters(rawDeepLink: String): Map<String, String> {
        val uri = rawDeepLink.toUriOrNull() ?: return emptyMap()
        return buildMap {
            appendParameters(uri.rawQuery)
            appendParameters(uri.rawFragment)
        }
    }

    private fun MutableMap<String, String>.appendParameters(raw: String?) {
        raw.orEmpty()
            .split('&')
            .filter(String::isNotBlank)
            .forEach { part ->
                val pieces = part.split('=', limit = 2)
                val key = decode(pieces.firstOrNull().orEmpty())
                if (key.isNotBlank()) {
                    val value = decode(pieces.getOrElse(1) { "" })
                    put(key, value)
                }
            }
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }
            .getOrDefault(value)

    private fun String.toUriOrNull(): URI? =
        takeIf { it.isNotBlank() }
            ?.let { runCatching { URI(it) }.getOrNull() }
}
