package com.afilishop.app.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class BackendFailureTest {
    @Test fun apiErrorsHaveDistinctSafeMessages() {
        val cases = listOf(
            Triple(401, "{}", BackendFailureKind.AUTHENTICATION),
            Triple(400, "{\"error_code\":\"refresh_token_not_found\"}", BackendFailureKind.AUTHENTICATION),
            Triple(403, "{}", BackendFailureKind.PERMISSION),
            Triple(400, "{\"code\":\"42501\"}", BackendFailureKind.PERMISSION),
            Triple(400, "{\"code\":\"42703\"}", BackendFailureKind.SCHEMA),
            Triple(503, "<html>unavailable</html>", BackendFailureKind.UNAVAILABLE),
            Triple(400, "{\"code\":{}}", BackendFailureKind.RESPONSE),
        )
        cases.forEach { (status, body, expected) ->
            val failure = BackendFailure.http(status, "catálogo", body)
            assertEquals(expected, failure.kind)
            assertFalse(failure.message.orEmpty().contains("HTTP $status"))
            assertFalse(failure.message.orEmpty().contains("RPC", ignoreCase = true))
        }
        val failure = BackendFailure.http(403, "favoritos", "{\"message\":\"secret-token private-record\"}")
        assertFalse(failure.message.orEmpty().contains("secret-token"))
        assertTrue(failure.message.orEmpty().contains("permissão", ignoreCase = true))
        assertTrue(backendFailureMessage(IOException(), "vídeos").contains("conexão"))
    }

    @Test(expected = CancellationException::class)
    fun closingScreenIsNotReportedAsBackendFailure() {
        backendFailureMessage(CancellationException("screen closed"))
    }
}
