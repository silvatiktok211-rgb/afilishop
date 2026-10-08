package com.afilishop.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class SocialModerationReceipt(
    val accepted: Boolean = false,
    val id: String? = null,
    val reason: String = "unavailable",
    val strikes: Int = 0,
    @SerialName("blocked_until") val blockedUntil: String? = null,
    @SerialName("conversation_locked") val conversationLocked: Boolean = false,
) {
    fun requireAccepted(): SocialModerationReceipt {
        if (!accepted) throw SocialModerationRejected(this)
        return this
    }

    // Do not expose server evidence or offending text in public error messages.
    fun userMessage(): String = when (reason) {
        "profanity" -> if (strikes <= 1) {
            "Esse texto não foi enviado. Evite palavrões; este é seu primeiro aviso."
        } else commentPauseMessage()
        "comment_pause" -> commentPauseMessage()
        "sexual_content" -> "Esse texto não foi enviado. Remova o conteúdo sexual."
        "minor_age_exchange" -> if (conversationLocked) "Conversa indisponível por segurança. O caso será revisado."
            else "Esse comentário não foi enviado por segurança. O caso será revisado."
        "conversation_locked" -> "Conversa indisponível por segurança. O caso será revisado."
        "minor_sexual_or_grooming", "safety_pause" -> "Sua comunicação está temporariamente pausada por segurança. O caso será revisado."
        "rate_limited" -> "Aguarde um minuto antes de tentar novamente."
        else -> "Não foi possível enviar este texto. Tente novamente."
    }

    private fun commentPauseMessage(): String {
        val until = runCatching {
            Instant.parse(blockedUntil).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm", Locale("pt", "BR")))
        }.getOrNull()
        return if (until == null) "Seus comentários estão temporariamente pausados. Você pode continuar usando o app."
        else "Comentários pausados até $until. Você pode continuar usando o app."
    }
}

class SocialModerationRejected(val receipt: SocialModerationReceipt) : Exception(receipt.userMessage())

@Serializable
data class SocialSafetyViolation(
    val id: String,
    @SerialName("actor_id") val actorId: String,
    @SerialName("penalized_user_id") val penalizedUserId: String? = null,
    val kind: String,
    val reason: String,
    val content: String,
    val context: JsonObject = JsonObject(emptyMap()),
    @SerialName("rule_ids") val ruleIds: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String,
    @SerialName("blocked_until") val blockedUntil: String? = null,
    @SerialName("review_decision") val reviewDecision: String? = null,
)

/** Create once per submission. Authentication refresh reuses this same body/UUID. */
fun socialTextSubmission(
    kind: String, targetId: String, content: String,
    parentId: String? = null, attachmentType: String? = null, attachmentUrl: String? = null,
    requestId: String = UUID.randomUUID().toString(),
): JsonObject = JsonObject(mapOf(
    "_kind" to JsonPrimitive(kind), "_target_id" to JsonPrimitive(targetId),
    "_content" to JsonPrimitive(content.trim()), "_request_id" to JsonPrimitive(requestId),
    "_parent_id" to (parentId?.let(::JsonPrimitive) ?: JsonNull),
    "_attachment_type" to (attachmentType?.let(::JsonPrimitive) ?: JsonNull),
    "_attachment_url" to (attachmentUrl?.let(::JsonPrimitive) ?: JsonNull),
))

fun socialTextEdit(kind: String, id: String, content: String): JsonObject = JsonObject(mapOf(
    "_kind" to JsonPrimitive(kind), "_id" to JsonPrimitive(id),
    "_content" to JsonPrimitive(content.trim()), "_request_id" to JsonPrimitive(UUID.randomUUID().toString()),
))
