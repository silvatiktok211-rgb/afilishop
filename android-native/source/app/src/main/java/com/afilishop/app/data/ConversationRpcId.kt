package com.afilishop.app.data

import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/** PostgREST RPC returning uuid is encoded as a JSON string. Ktor may
 * return the raw text when requesting String, including its quote marks. */
internal fun parseConversationRpcId(body: String): String? {
    val raw = body.trim()
    val candidate = if (raw.startsWith('"')) {
        val primitive = runCatching { Json.parseToJsonElement(raw) as? JsonPrimitive }.getOrNull()
        primitive?.takeIf { it.isString }?.content ?: return null
    } else raw
    val uuid = runCatching { UUID.fromString(candidate) }.getOrNull() ?: return null
    return uuid.toString().takeIf { it.equals(candidate, ignoreCase = true) }
}
