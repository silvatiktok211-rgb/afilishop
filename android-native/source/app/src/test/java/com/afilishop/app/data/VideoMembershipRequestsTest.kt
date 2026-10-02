package com.afilishop.app.data

import com.afilishop.app.model.AuthSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class VideoMembershipRequestsTest {
    @Test fun expiredWriteRenewsOnceAndConfirmsWithNewToken() = runBlocking {
        var writes = 0
        var refreshes = 0
        HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                writes++
                if (request.headers["Authorization"] == "Bearer expired") {
                    respond("{\"code\":\"PGRST301\"}", HttpStatusCode.Unauthorized)
                } else {
                    assertEquals("Bearer renewed", request.headers["Authorization"])
                    assertEquals("resolution=ignore-duplicates,return=minimal", request.headers["Prefer"])
                    respond("", HttpStatusCode.Created)
                }
            } else {
                assertEquals("Bearer renewed", request.headers["Authorization"])
                respond("[{\"video_id\":\"video-a\"}]")
            }
        }).use { client ->
            val api = VideoMembershipRequests(client, "https://example.test", "key") { stale ->
                assertEquals("expired", stale)
                refreshes++
                Result.success(AuthSession("renewed"))
            }
            assertTrue(api.set("video_likes", "user-a", "video-a", true, "expired"))
        }
        assertEquals(2, writes)
        assertEquals(1, refreshes)
    }

    @Test fun expiredConfirmationRenewsWithoutRepeatingTheWrite() = runBlocking {
        var writes = 0
        var reads = 0
        HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Delete) {
                writes++
                respond("", HttpStatusCode.NoContent)
            } else {
                reads++
                if (request.headers["Authorization"] == "Bearer expired") {
                    respond("{}", HttpStatusCode.Unauthorized)
                } else {
                    assertEquals("Bearer renewed", request.headers["Authorization"])
                    respond("[]")
                }
            }
        }).use { client ->
            val api = VideoMembershipRequests(client, "https://example.test", "key") {
                Result.success(AuthSession("renewed"))
            }
            assertFalse(api.set("video_saves", "user-a", "video-a", false, "expired"))
        }
        assertEquals(1, writes)
        assertEquals(2, reads)
    }

    @Test fun persistentUnauthorizedStopsAfterOneRetry() = runBlocking {
        var requests = 0
        var refreshes = 0
        HttpClient(MockEngine {
            requests++
            respond("{}", HttpStatusCode.Unauthorized)
        }).use { client ->
            val api = VideoMembershipRequests(client, "https://example.test", "key") {
                refreshes++
                Result.success(AuthSession("renewed"))
            }
            val failure = runCatching { api.set("video_likes", "user-a", "video-a", true, "expired") }.exceptionOrNull()
            assertTrue(failure is VideoMembershipException)
            assertEquals("HTTP_401", (failure as VideoMembershipException).code)
        }
        assertEquals(2, requests)
        assertEquals(1, refreshes)
    }

    @Test fun duplicateRetryUsesConflictIgnoreAndConfirmsMembership() = runBlocking {
        var writes = 0
        var reads = 0
        HttpClient(MockEngine { request ->
            assertEquals("Bearer session-a", request.headers["Authorization"])
            if (request.method == HttpMethod.Post) {
                writes++
                assertEquals("video_id,user_id", request.url.parameters["on_conflict"])
                assertEquals("resolution=ignore-duplicates,return=minimal", request.headers["Prefer"])
                respond("", HttpStatusCode.Created)
            } else {
                reads++
                assertEquals("eq.user-a", request.url.parameters["user_id"])
                assertEquals("eq.video-a", request.url.parameters["video_id"])
                respond("[{\"video_id\":\"video-a\"}]")
            }
        }).use { client ->
            val api = VideoMembershipRequests(client, "https://example.test", "public-key")
            repeat(2) { assertTrue(api.set("video_likes", "user-a", "video-a", true, "session-a")) }
        }
        assertEquals(2, writes)
        assertEquals(2, reads)
    }

    @Test fun unlikeConfirmsAbsenceAndScopesDeleteToUser() = runBlocking {
        HttpClient(MockEngine { request ->
            assertEquals("eq.user-a", request.url.parameters["user_id"])
            if (request.method == HttpMethod.Delete) respond("", HttpStatusCode.NoContent) else respond("[]")
        }).use { client ->
            assertFalse(VideoMembershipRequests(client, "https://example.test", "key").set("video_likes", "user-a", "video-a", false, "token"))
        }
    }

    @Test fun serverColumnFailureKeepsDiagnosticCodeWithoutLeakingDetails() = runBlocking {
        HttpClient(MockEngine {
            respond("{\"code\":\"42703\",\"message\":\"private database detail\"}", HttpStatusCode.BadRequest)
        }).use { client ->
            val failure = runCatching { VideoMembershipRequests(client, "https://example.test", "key").set("video_likes", "user-a", "video-a", true, "token") }.exceptionOrNull()
            assertTrue(failure is VideoMembershipException)
            assertEquals("42703", (failure as VideoMembershipException).code)
            assertFalse(failure.message.orEmpty().contains("private database"))
        }
    }

    @Test fun silentRowPolicyRejectionIsNotReportedAsSuccess() = runBlocking {
        HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Delete) respond("", HttpStatusCode.NoContent) else respond("[{\"video_id\":\"video-a\"}]")
        }).use { client ->
            val failure = runCatching { VideoMembershipRequests(client, "https://example.test", "key").set("video_saves", "user-a", "video-a", false, "token") }.exceptionOrNull()
            assertEquals("STATE_NOT_CONFIRMED", (failure as VideoMembershipException).code)
        }
    }

    @Test fun expiredSessionHasClearRecoveryMessage() = runBlocking {
        HttpClient(MockEngine { respond("{\"code\":\"PGRST303\"}", HttpStatusCode.Unauthorized) }).use { client ->
            val failure = runCatching { VideoMembershipRequests(client, "https://example.test", "key").set("video_likes", "user-a", "video-a", true, "token") }.exceptionOrNull()
            assertTrue(failure?.message.orEmpty().contains("Entre novamente"))
        }
    }

    @Test fun cancellationIsNeverTurnedIntoSuccessOrRetry() = runBlocking {
        HttpClient(MockEngine { throw CancellationException("cancelled") }).use { client ->
            val failure = runCatching { VideoMembershipRequests(client, "https://example.test", "key").set("video_likes", "user-a", "video-a", true, "token") }.exceptionOrNull()
            assertTrue(failure is CancellationException)
        }
    }
}
