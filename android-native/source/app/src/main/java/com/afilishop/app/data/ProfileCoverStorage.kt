package com.afilishop.app.data

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Storage's remove API deletes the binary object as well as its metadata. */
internal suspend fun deleteProfileCoverObject(
    client: HttpClient,
    supabaseUrl: String,
    apiKey: String,
    accessToken: String,
    ownerId: String,
    path: String,
): Boolean {
    if (accessToken.isBlank() || !validProfileCoverPath(ownerId, path)) return false
    return try {
        val response = client.delete("${supabaseUrl.trimEnd('/')}/storage/v1/object/profile-covers") {
            header("apikey", apiKey)
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(JsonObject(mapOf("prefixes" to JsonArray(listOf(JsonPrimitive(path))))).toString())
        }
        // A generic 404 can mean an invalid route or unavailable bucket, not successful deletion.
        response.status.value in 200..299 && Json.parseToJsonElement(response.bodyAsText()) is JsonArray
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
}
