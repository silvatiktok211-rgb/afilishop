package com.afilishop.app.auth

import java.net.URI
import java.net.URLDecoder

internal object OAuthDeepLink {
    private const val APP_SCHEME = "afilishop"
    private val APP_CALLBACK_HOSTS = setOf("auth-callback", "oauth-callback")
    private const val HTTPS_CALLBACK_HOST = "afilishop.lovable.app"
    private const val HTTPS_CALLBACK_PATH = "/mobile-oauth-callback.html"

    fun isGoogleCallback(rawDeepLink: String): Boolean {
        val uri = rawDeepLink.toUriOrNull() ?: return false
        val customSchemeCallback =
            uri.scheme.equals(APP_SCHEME, ignoreCase = true) &&
                APP_CALLBACK_HOSTS.any { uri.host.equals(it, ignoreCase = true) }
        val verifiedHttpsCallback =
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals(HTTPS_CALLBACK_HOST, ignoreCase = true) &&
                uri.path?.trimEnd('/') == HTTPS_CALLBACK_PATH

        return customSchemeCallback || verifiedHttpsCallback
    }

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
