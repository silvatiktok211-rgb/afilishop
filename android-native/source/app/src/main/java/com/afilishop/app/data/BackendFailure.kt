package com.afilishop.app.data

import java.io.IOException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class BackendFailureKind { CONNECTION, AUTHENTICATION, PERMISSION, SCHEMA, UNAVAILABLE, RESPONSE }

class BackendFailure(
    val kind: BackendFailureKind,
    val status: Int?,
    val code: String?,
    message: String,
) : IOException(message) {
    companion object {
        fun http(status: Int, resource: String, body: String): BackendFailure {
            val payload = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            val code = runCatching {
                payload?.get("code")?.jsonPrimitive?.contentOrNull
                    ?: payload?.get("error_code")?.jsonPrimitive?.contentOrNull
                    ?: payload?.get("error")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            val kind = when {
                code == "42501" || status == 403 -> BackendFailureKind.PERMISSION
                status == 401 || code in setOf("invalid_grant", "invalid_credentials", "bad_jwt", "session_not_found", "session_expired", "refresh_token_not_found", "refresh_token_already_used") -> BackendFailureKind.AUTHENTICATION
                code in setOf("42703", "42P01", "PGRST200", "PGRST202", "PGRST204", "PGRST205") -> BackendFailureKind.SCHEMA
                status == 408 || status == 429 || status >= 500 -> BackendFailureKind.UNAVAILABLE
                else -> BackendFailureKind.RESPONSE
            }
            val detail = when (kind) {
                BackendFailureKind.PERMISSION -> "Acesso não permitido a $resource. Verifique as permissões da conta e as regras de acesso (RLS)."
                BackendFailureKind.AUTHENTICATION -> "A autenticação de $resource foi recusada. Entre novamente ou verifique a configuração pública do aplicativo."
                BackendFailureKind.SCHEMA -> "A consulta de $resource é incompatível com a API."
                BackendFailureKind.UNAVAILABLE -> "O backend está temporariamente indisponível ao carregar $resource. Tente novamente."
                else -> "Não foi possível carregar $resource."
            }
            // Never expose response bodies, keys, credentials or user records in the UI.
            return BackendFailure(kind, status, code, "$detail (HTTP $status)")
        }
    }
}

fun backendFailureMessage(error: Throwable, resource: String = "dados"): String {
    if (error is CancellationException) throw error
    return when (error) {
        is BackendFailure -> error.message.orEmpty()
        is SerializationException -> "A resposta de $resource não pôde ser interpretada pelo aplicativo."
        is UnknownHostException -> "Não foi possível localizar o backend. Verifique sua conexão."
        is IOException -> "Falha de conexão ao carregar $resource. Tente novamente."
        else -> "Não foi possível carregar $resource. Tente novamente."
    }
}
