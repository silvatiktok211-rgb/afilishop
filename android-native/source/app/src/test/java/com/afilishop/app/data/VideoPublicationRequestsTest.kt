package com.afilishop.app.data

import com.afilishop.app.model.SocialVideoInsert
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class VideoPublicationRequestsTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    @Test fun publicationKeepsTheSameIdAndConfirmsTheOwnersRow() = runBlocking {
        var writes = 0
        val client = HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                writes++
                assertEquals("id", request.url.parameters["on_conflict"])
                assertEquals("resolution=ignore-duplicates,return=minimal", request.headers["Prefer"])
                respond("", HttpStatusCode.Created)
            } else {
                assertEquals("eq.stable-id", request.url.parameters["id"])
                assertEquals("eq.owner", request.url.parameters["user_id"])
                respond("""[{"id":"stable-id","user_id":"owner","video_url":"https://example.test/video.mp4"}]""", headers = jsonHeaders)
            }
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = false }) } }
        val api = VideoPublicationRequests(client, "https://example.test", "key")
        val draft = SocialVideoInsert("owner", "https://example.test/video.mp4", id = "stable-id")
        assertEquals("stable-id", api.publish(draft, "session").id)
        assertEquals("stable-id", api.publish(draft, "session").id)
        assertEquals(2, writes)
        client.close()
    }
    @Test fun anUnconfirmedWriteIsNotSuccess() = runBlocking {
        val client = HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Post) respond("", HttpStatusCode.Created)
            else respond("[]", headers = jsonHeaders)
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = false }) } }
        assertTrue(runCatching { VideoPublicationRequests(client, "https://example.test", "key").publish(SocialVideoInsert("owner", "video", id = "id"), "token") }.isFailure)
        client.close()
    }
}
