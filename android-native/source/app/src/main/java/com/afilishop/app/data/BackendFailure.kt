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
                BackendFailureKind.PERMISSION -> "Sua conta não tem permissão para concluir esta ação."
                BackendFailureKind.AUTHENTICATION -> "Sua sessão expirou. Entre novamente para continuar."
                BackendFailureKind.SCHEMA -> "Este recurso está passando por uma atualização. Tente novamente em instantes."
                BackendFailureKind.UNAVAILABLE -> "O AfiliShop está com dificuldade para responder agora. Tente novamente em instantes."
                else -> "Não conseguimos ${friendlyAction(resource)} agora. Tente novamente."
            }
            // Never expose response bodies, keys, credentials or user records in the UI.
            return BackendFailure(kind, status, code, detail)
        }
    }
}

fun backendFailureMessage(error: Throwable, resource: String = "dados"): String {
    if (error is CancellationException) throw error
    return when (error) {
        is SocialModerationRejected -> error.receipt.userMessage()
        is BackendFailure -> when (error.kind) {
            BackendFailureKind.AUTHENTICATION -> "Sua sessão expirou. Entre novamente para continuar."
            BackendFailureKind.PERMISSION -> "Sua conta não tem permissão para concluir esta ação."
            BackendFailureKind.SCHEMA -> "Este recurso está passando por uma atualização. Tente novamente em instantes."
            BackendFailureKind.UNAVAILABLE -> "O AfiliShop está com dificuldade para responder agora. Tente novamente em instantes."
            BackendFailureKind.CONNECTION -> "Sua conexão parece instável. Confira sua internet e tente novamente."
            BackendFailureKind.RESPONSE -> "Não conseguimos ${friendlyAction(resource)} agora. Tente novamente."
        }
        is SerializationException -> "Não conseguimos ${friendlyAction(resource)} agora. Tente novamente."
        is UnknownHostException -> "Sem conexão com o AfiliShop. Confira sua internet e tente novamente."
        is IOException -> "Sua conexão parece instável. Confira sua internet e tente novamente."
        else -> "Não conseguimos ${friendlyAction(resource)} agora. Tente novamente."
    }
}

private fun friendlyAction(resource: String): String = when (resource.trim().lowercase()) {
    "catálogo" -> "carregar o catálogo"
    "vídeos", "video", "videos" -> "carregar os vídeos"
    "sessão" -> "validar sua sessão"
    "sincronização" -> "atualizar seus dados"
    "categoria" -> "carregar esta categoria"
    "pesquisa" -> "fazer a pesquisa"
    "login" -> "entrar na sua conta"
    "cadastro" -> "criar sua conta"
    "favoritos" -> "atualizar seus favoritos"
    "carteira" -> "carregar sua carteira"
    "conversa" -> "abrir a conversa"
    "mensagens" -> "carregar as mensagens"
    "mensagem" -> "enviar a mensagem"
    "comentário" -> "atualizar o comentário"
    "comentários" -> "carregar os comentários"
    "curtida" -> "registrar sua curtida"
    "perfil" -> "atualizar o perfil"
    "foto de perfil" -> "atualizar sua foto de perfil"
    "conta" -> "atualizar sua conta"
    "banner" -> "atualizar o banner"
    "plano" -> "atualizar o plano"
    "preço" -> "atualizar o preço"
    "moderação do vídeo" -> "atualizar a moderação do vídeo"
    "painel administrativo" -> "carregar o painel administrativo"
    else -> "concluir esta ação"
}
