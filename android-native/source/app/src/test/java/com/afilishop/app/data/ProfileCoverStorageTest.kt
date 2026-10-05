package com.afilishop.app.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class ProfileCoverStorageTest {
    private val path = "$PROFILE_COVER_AUDIO_OWNER/90000000-0000-0000-0000-000000000011.mp4"

    @Test fun deletesTheExactOwnedObjectUsingStoragesRemoveContract() = runBlocking {
        val client = HttpClient(MockEngine { request ->
            assertEquals(HttpMethod.Delete, request.method)
            assertEquals("/storage/v1/object/profile-covers", request.url.encodedPath)
            assertEquals("Bearer session", request.headers["Authorization"])
            assertEquals("public-key", request.headers["apikey"])
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(listOf(path), body["prefixes"]!!.jsonArray.map { it.jsonPrimitive.content })
            respond("[{\"name\":\"$path\"}]", HttpStatusCode.OK)
        })
        try { assertTrue(deleteProfileCoverObject(client, "https://example.invalid", "public-key", "session", PROFILE_COVER_AUDIO_OWNER, path)) }
        finally { client.close() }
    }

    @Test fun failuresAndWrongRouteResponsesMustKeepTheCleanupPending() = runBlocking {
        for (status in listOf(HttpStatusCode.NotFound, HttpStatusCode.Forbidden, HttpStatusCode.InternalServerError)) {
            val client = HttpClient(MockEngine { respond("{}", status) })
            try { assertFalse(deleteProfileCoverObject(client, "https://example.invalid", "key", "session", PROFILE_COVER_AUDIO_OWNER, path)) }
            finally { client.close() }
        }
        val client = HttpClient(MockEngine { respond("not storage JSON", HttpStatusCode.OK) })
        try { assertFalse(deleteProfileCoverObject(client, "https://example.invalid", "key", "session", PROFILE_COVER_AUDIO_OWNER, path)) }
        finally { client.close() }
    }

    @Test fun alreadyRemovedObjectsAllowIdempotentCleanup() = runBlocking {
        val client = HttpClient(MockEngine { respond("[]", HttpStatusCode.OK) })
        try { assertTrue(deleteProfileCoverObject(client, "https://example.invalid", "key", "session", PROFILE_COVER_AUDIO_OWNER, path)) }
        finally { client.close() }
    }

    @Test fun neverSendsARequestForAnotherUsersPath() = runBlocking {
        val client = HttpClient(MockEngine { error("No request is authorized") })
        try {
            assertFalse(deleteProfileCoverObject(client, "https://example.invalid", "key", "session", "90000000-0000-0000-0000-000000000002", path))
            assertFalse(deleteProfileCoverObject(client, "https://example.invalid", "key", "", PROFILE_COVER_AUDIO_OWNER, path))
        } finally { client.close() }
    }
}
