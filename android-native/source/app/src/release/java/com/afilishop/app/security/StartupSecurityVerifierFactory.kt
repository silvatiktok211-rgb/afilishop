package com.afilishop.app.security

import android.app.Activity
import android.content.Context
import android.util.Base64
import com.afilishop.app.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.contentType
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
private data class StartupIntegrityRequest(
    val requestHash: String,
    val integrityToken: String,
)

@Serializable
private data class StartupIntegrityResponse(
    val ok: Boolean = false,
    val allowed: Boolean = false,
    val reason: String? = null,
    val message: String? = null,
)

private class PlayIntegrityStartupSecurityVerifier(
    context: Context,
) : StartupSecurityVerifier {
    private val appContext = context.applicationContext
    private val integrityManager by lazy {
        IntegrityManagerFactory.createStandard(appContext)
    }
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val client = HttpClient(Android) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 20_000
        }
        expectSuccess = false
    }

    @Volatile
    private var tokenProvider: StandardIntegrityManager.StandardIntegrityTokenProvider? = null

    @Volatile
    private var prepareTask: Task<StandardIntegrityManager.StandardIntegrityTokenProvider>? = null

    override fun warmUp() {
        startPrepareTask()
    }

    override suspend fun verify(): StartupSecurityResult {
        return try {
            val requestHash = freshRequestHash()
            val integrityToken = requestIntegrityToken(requestHash)
            val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
            if (baseUrl.isBlank()) {
                return StartupSecurityResult.Retryable(
                    "O serviço de segurança do AfiliShop não está configurado.",
                )
            }

            val response = client.post("$baseUrl/api/mobile/integrity/startup") {
                contentType(ContentType.Application.Json)
                setBody(
                    StartupIntegrityRequest(
                        requestHash = requestHash,
                        integrityToken = integrityToken,
                    ),
                )
            }
            val payload = runCatching { response.body<StartupIntegrityResponse>() }
                .getOrElse {
                    return StartupSecurityResult.Retryable(
                        "Não conseguimos validar a segurança do AfiliShop agora. Tente novamente.",
                    )
                }

            when {
                response.status.isSuccess() && payload.allowed -> StartupSecurityResult.Allowed
                response.status.value in 400..499 -> StartupSecurityResult.Blocked(
                    payload.message ?: "Este dispositivo não passou na verificação de segurança.",
                )
                else -> StartupSecurityResult.Retryable(
                    payload.message ?: "Não conseguimos validar a segurança do AfiliShop agora. Tente novamente.",
                )
            }
        } catch (_: Exception) {
            StartupSecurityResult.Retryable(
                "Não conseguimos validar a segurança do AfiliShop. Confira sua internet e tente novamente.",
            )
        }
    }

    private suspend fun requestIntegrityToken(requestHash: String): String {
        val provider = tokenProvider ?: prepareProvider().also { tokenProvider = it }
        return try {
            provider.request(
                StandardIntegrityManager.StandardIntegrityTokenRequest.builder()
                    .setRequestHash(requestHash)
                    .build(),
            ).awaitTask().token()
        } catch (first: Exception) {
            // Prepared providers can expire. One clean re-prepare avoids trapping a
            // legitimate user in a permanent retry loop.
            tokenProvider = null
            val freshProvider = prepareProvider().also { tokenProvider = it }
            freshProvider.request(
                StandardIntegrityManager.StandardIntegrityTokenRequest.builder()
                    .setRequestHash(requestHash)
                    .build(),
            ).awaitTask().token()
        }
    }

    private fun startPrepareTask(): Task<StandardIntegrityManager.StandardIntegrityTokenProvider> {
        tokenProvider?.let { provider ->
            return com.google.android.gms.tasks.Tasks.forResult(provider)
        }
        prepareTask?.let { return it }

        val task = integrityManager.prepareIntegrityToken(
            StandardIntegrityManager.PrepareIntegrityTokenRequest.builder()
                .setCloudProjectNumber(BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER)
                .build(),
        )
        prepareTask = task
        task.addOnSuccessListener { provider ->
            tokenProvider = provider
        }
        task.addOnCompleteListener {
            prepareTask = null
        }
        return task
    }

    private suspend fun prepareProvider(): StandardIntegrityManager.StandardIntegrityTokenProvider {
        tokenProvider?.let { return it }
        return startPrepareTask().awaitTask()
    }

    private fun freshRequestHash(): String {
        val nonce = ByteArray(32).also(SecureRandom()::nextBytes)
        val digest = MessageDigest.getInstance("SHA-256").digest(nonce)
        return Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }
}

private suspend fun <T> Task<T>.awaitTask(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            continuation.cancel()
        }
    }

fun createStartupSecurityVerifier(activity: Activity): StartupSecurityVerifier =
    PlayIntegrityStartupSecurityVerifier(activity)
