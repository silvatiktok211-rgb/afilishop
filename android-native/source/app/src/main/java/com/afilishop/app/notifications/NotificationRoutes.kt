package com.afilishop.app.notifications

import android.net.Uri
import java.text.Normalizer
import java.util.Locale

/** Converte links do site/push em destinos existentes no app nativo. */
fun notificationDestination(rawLink: String?): String? {
    if (rawLink.isNullOrBlank()) return null
    val uri = runCatching {
        Uri.parse(if (rawLink.contains("://")) rawLink else "https://afilishop.local/${rawLink.trimStart('/')}")
    }.getOrNull() ?: return null

    val segments = uri.pathSegments.filter { it.isNotBlank() }
    val first = segments.firstOrNull()?.normalized().orEmpty()
    val second = segments.getOrNull(1)?.takeIf { it.isNotBlank() }
    val videoId = uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }

    return when (first) {
        "produto", "produtos", "product" -> second?.let { "product/$it" } ?: "explore"
        "perfil", "profile" -> second?.let { "profile/$it" } ?: "profile"
        "loja", "store" -> second?.let { "store/$it" } ?: "explore"
        "mensagem", "mensagens", "conversation" -> second?.let { "conversation/$it" } ?: "community"
        "comunidade", "community" -> "community"
        "notificacoes", "notifications" -> "notifications"
        "buscar", "busca", "search", "explorar", "explore" -> "explore"
        "postar", "publicar", "upload" -> "upload"
        "ao-vivo", "live", "lives" -> "lives"
        "vip", "planos", "dashboard-vip" -> "vip"
        "conta", "account" -> when (second?.normalized()) {
            "configuracoes", "settings" -> "settings"
            "perfil", "profile" -> "profile"
            else -> "account"
        }
        "videos", "video" -> videoId?.let { "video/$it" }
            ?: second?.let { "video/$it" }
            ?: "videos"
        "home", "" -> "home"
        else -> null
    }
}

private fun String.normalized(): String = Normalizer
    .normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace("\\p{M}+".toRegex(), "")
