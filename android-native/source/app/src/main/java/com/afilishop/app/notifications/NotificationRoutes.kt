package com.afilishop.app.notifications

import com.afilishop.app.BuildConfig
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale

/** Only application links map to existing native destinations. */
fun notificationDestination(rawLink: String?): String? {
    if (rawLink.isNullOrBlank() || rawLink.length > 1000) return null
    val uri = runCatching { URI(rawLink.trim()) }.getOrNull() ?: return null
    if (uri.isAbsolute || uri.rawAuthority != null) {
        val apiHost = runCatching { URI(BuildConfig.API_BASE_URL).host }.getOrNull()
        if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443) ||
            uri.host?.lowercase(Locale.ROOT) !in setOf(apiHost, "afilishop.lovable.app", "afilishop.com", "www.afilishop.com")) return null
    }
    val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
    val first = segments.firstOrNull()?.normalized().orEmpty()
    val second = segments.getOrNull(1)
    val idPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun target(prefix: String, id: String?, fallback: String): String? =
        if (id == null) fallback else id.takeIf(idPattern::matches)?.let { "$prefix/$it" }
    val query = runCatching {
        uri.rawQuery.orEmpty().split('&').mapNotNull { part ->
            val pair = part.split('=', limit = 2)
            if (pair.size == 2) pair[0] to URLDecoder.decode(pair[1], StandardCharsets.UTF_8.name()) else null
        }.toMap()
    }.getOrDefault(emptyMap())
    return when (first) {
        "produto", "produtos", "product" -> target("product", second, "explore")
        "perfil", "profile" -> target("profile", second, "profile")
        "video", "videos" -> {
            val video = query["v"] ?: query["videoId"] ?: query["video_id"] ?: second
            val route = target("videos", video, "videos")
            val comment = query["commentId"] ?: query["comment_id"] ?: query["comment"] ?: query["activityComment"]
            if (route != null && video != null && comment != null && idPattern.matches(comment))
                "$route?activityComment=$comment"
            else route
        }
        "loja", "store" -> if (second == null) "explore" else second.takeIf { Regex("[a-zA-Z0-9_-]+").matches(it) }?.let { "store/$it" }
        "mensagem", "mensagens", "conversation" -> target("conversation",
            second ?: query["conversationId"] ?: query["conversation_id"], "community")
        "comunidade", "community" -> "community"
        "notificacoes", "notifications" -> "notifications"
        "buscar", "busca", "search", "explorar", "explore" -> "explore"
        "postar", "publicar", "upload" -> "upload"
        "ao-vivo", "live", "lives" -> "lives"
        "vip", "planos", "dashboard-vip" -> "vip"
        "commercial-account", "conta-comercial" -> "commercial-account"
        "conta", "account" -> when (second?.normalized()) {
            "configuracoes", "settings" -> "settings"
            "perfil", "profile" -> "profile"
            null -> "account"
            else -> null
        }
        "home", "" -> if (segments.size <= 1) "home" else null
        else -> null
    }
}

private fun String.normalized(): String = Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace("\\p{M}+".toRegex(), "")

/** Accept only first-party links and validated structured FCM identifiers. */
internal fun notificationEventDestination(
    link: String?, type: String?, videoId: String? = null, commentId: String? = null,
    conversationId: String? = null,
): String? {
    val route = notificationDestination(link)
    if (type in setOf("message", "new_message")) {
        if (route?.startsWith("conversation/") == true) return route
        if (conversationId != null) return notificationDestination("/conversation/$conversationId")
        return route
    }
    if (type in setOf("video_comment", "video_reply")) {
        val id = route?.takeIf { it.startsWith("videos/") }?.substringAfter("videos/")?.substringBefore('?') ?: videoId
        if (route?.contains("?activityComment=") == true) return route
        if (id != null && commentId != null) {
            val exact = notificationDestination("/videos?v=$id&commentId=$commentId")
            if (exact?.contains("?activityComment=") == true) return exact
        }
        if (id != null) return notificationDestination("/videos?v=$id")?.let { "$it?activityComment=open" }
    }
    return route
}
