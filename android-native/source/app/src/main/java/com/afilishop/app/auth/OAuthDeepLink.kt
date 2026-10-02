package com.afilishop.app.auth

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

internal object OAuthDeepLink {
    private const val APP_SCHEME = "afilishop"
    private const val APP_CALLBACK_HOST = "oauth-callback"
    const val HTTPS_CALLBACK_HOST = "afilishop.lovable.app"
    const val HTTPS_CALLBACK_PATH = "/mobile-oauth-callback.html"
    private const val MANAGED_OAUTH_PATH = "/~oauth/initiate"
    private val allowedPackages = setOf("com.afilishop.app", "com.afilishop.app.debug")
    private val statePattern = Regex("^[A-Za-z0-9_-]{32,128}$")

    /**
     * Usa a entrada mobile já existente no site. A página inicia o OAuth pelo
     * SDK oficial da Lovable e devolve a sessão pela ponte de retorno Android.
     */
    fun siteGoogleUrl(appBaseUrl: String, state: String, appPackage: String): String? {
        if (!statePattern.matches(state) || appPackage !in allowedPackages) return null
        val base = appBaseUrl.trimEnd('/').toUriOrNull() ?: return null
        if (
            !base.scheme.equals("https", ignoreCase = true) ||
            !base.host.equals(HTTPS_CALLBACK_HOST, ignoreCase = true) ||
            base.port !in setOf(-1, 443) ||
            !base.userInfo.isNullOrBlank() ||
            !base.rawQuery.isNullOrBlank() ||
            !base.rawFragment.isNullOrBlank() ||
            !base.path.isNullOrBlank()
        ) {
            return null
        }

        return "https://$HTTPS_CALLBACK_HOST/login?mobile_oauth=google" +
            "&oauth_state=${encode(state)}&app_package=${encode(appPackage)}"
    }

    /**
     * Google OAuth direto no Supabase. O redirect final volta para o esquema
     * nativo do APK; nenhuma página ou função da Lovable participa do login.
     */
    fun supabaseGoogleUrl(supabaseUrl: String, state: String, appPackage: String): String? {
        if (!statePattern.matches(state) || appPackage !in allowedPackages) return null
        val base = supabaseUrl.trimEnd('/').toUriOrNull() ?: return null
        if (
            !base.scheme.equals("https", ignoreCase = true) ||
            base.host.isNullOrBlank() ||
            !base.host.endsWith(".supabase.co", ignoreCase = true) ||
            base.port !in setOf(-1, 443) ||
            !base.userInfo.isNullOrBlank() ||
            !base.rawQuery.isNullOrBlank() ||
            !base.rawFragment.isNullOrBlank()
        ) {
            return null
        }

        val callback = buildString {
            append(APP_SCHEME)
            append("://")
            append(APP_CALLBACK_HOST)
            append("?oauth_state=")
            append(encode(state))
            append("&app_package=")
            append(encode(appPackage))
        }
        val origin = "https://${base.host}"
        return buildString {
            append(origin)
            append("/auth/v1/authorize")
            append("?provider=google")
            append("&redirect_to=")
            append(encode(callback))
            append("&prompt=select_account")
        }
    }

    /**
     * Abre o mesmo Google OAuth gerenciado pela Lovable usado pelo site.
     *
     * O broker da Lovable aceita redirect_uri de aplicativo. Retornar direto
     * para afilishop:// evita depender do App Link HTTPS, que só pode ser
     * verificado quando o domínio publica o certificado real do app nativo.
     */
    fun managedGoogleUrl(appBaseUrl: String, state: String, appPackage: String): String? {
        if (!statePattern.matches(state) || appPackage !in allowedPackages) return null
        val base = appBaseUrl.trimEnd('/').toUriOrNull() ?: return null
        if (
            !base.scheme.equals("https", ignoreCase = true) ||
            !base.host.equals(HTTPS_CALLBACK_HOST, ignoreCase = true) ||
            base.port !in setOf(-1, 443) ||
            !base.userInfo.isNullOrBlank() ||
            !base.rawQuery.isNullOrBlank() ||
            !base.rawFragment.isNullOrBlank()
        ) {
            return null
        }

        val origin = "https://$HTTPS_CALLBACK_HOST"
        val callback = buildString {
            append(APP_SCHEME)
            append("://")
            append(APP_CALLBACK_HOST)
            append("?oauth_state=")
            append(encode(state))
            append("&app_package=")
            append(encode(appPackage))
        }
        return buildString {
            append(origin)
            append(MANAGED_OAUTH_PATH)
            append("?provider=google")
            append("&redirect_uri=")
            append(encode(callback))
            append("&state=")
            append(encode(state))
            append("&prompt=select_account")
        }
    }

    fun isGoogleCallback(rawDeepLink: String): Boolean {
        val uri = rawDeepLink.toUriOrNull() ?: return false
        val customSchemeCallback =
            uri.scheme.equals(APP_SCHEME, ignoreCase = true) &&
                uri.host.equals(APP_CALLBACK_HOST, ignoreCase = true)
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

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }
            .getOrDefault(value)

    private fun String.toUriOrNull(): URI? =
        takeIf { it.isNotBlank() }
            ?.let { runCatching { URI(it) }.getOrNull() }
}
