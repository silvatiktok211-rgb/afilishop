package com.afilishop.app.data

import android.content.Context
import android.net.Uri
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlinx.serialization.Serializable
import java.io.FilterInputStream
import java.io.InputStream

@Serializable
private data class R2UploadUrlRequest(
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val path: String,
)

@Serializable
private data class R2UploadUrlResponse(
    val uploadUrl: String,
    val playbackUrl: String,
    val objectKey: String,
)

@Serializable
private data class R2DeleteRequest(
    val path: String,
)

private class R2UploadProgressInputStream(
    input: InputStream,
    private val totalBytes: Long,
    private val onProgress: (Int) -> Unit,
) : FilterInputStream(input) {
    private var bytesRead = 0L
    private var lastProgress = -1

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) report(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, length)
        if (count > 0) report(count)
        return count
    }

    private fun report(count: Int) {
        bytesRead += count
        if (totalBytes <= 0L) return
        val progress = ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
        if (progress != lastProgress) {
            lastProgress = progress
            onProgress(progress)
        }
    }
}

/**
 * Cliente exclusivo da infraestrutura Cloudflare R2.
 *
 * O R2 NÃO é o banco do AfiliShop. Ele recebe somente arquivos de vídeo
 * publicados e devolve a URL de reprodução. Autenticação, perfis, produtos,
 * mensagens, VIP, métricas e metadados continuam no Supabase principal.
 */
internal class R2VideoStorageClient(
    context: Context,
    private val client: HttpClient,
    bridgeBaseUrl: String,
) {
    private val appContext = context.applicationContext
    private val bridgeBaseUrl = bridgeBaseUrl.trimEnd('/')

    val configured: Boolean
        get() = bridgeBaseUrl.isNotBlank()

    suspend fun upload(
        path: String,
        contentUri: Uri,
        contentType: String,
        bearerToken: String,
        onProgress: (Int) -> Unit,
    ): String? {
        if (!configured || path.isBlank() || bearerToken.isBlank()) return null
        if (!handlesUpload("videos", contentType)) return null

        val objectLength = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(contentUri, "r")
                ?.use { descriptor -> descriptor.length.takeIf { it > 0 } }
        }.getOrNull() ?: return null

        val target = runCatching {
            val presign = client.post("$bridgeBaseUrl/r2-upload-url") {
                bearerAuth(bearerToken)
                header("Content-Type", "application/json")
                timeout {
                    requestTimeoutMillis = 30_000
                    socketTimeoutMillis = 30_000
                }
                setBody(
                    R2UploadUrlRequest(
                        fileName = path.substringAfterLast('/'),
                        contentType = contentType.lowercase(),
                        sizeBytes = objectLength,
                        path = path,
                    ),
                )
            }
            if (presign.status.value !in 200..299) return@runCatching null
            presign.body<R2UploadUrlResponse>()
                .takeIf { it.uploadUrl.isNotBlank() && it.playbackUrl.isNotBlank() }
        }.getOrNull() ?: return null

        val resolvedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)

        val upload = runCatching {
            client.put(target.uploadUrl) {
                timeout {
                    requestTimeoutMillis = 10 * 60_000
                    socketTimeoutMillis = 10 * 60_000
                }
                setBody(
                    object : OutgoingContent.ReadChannelContent() {
                        override val contentType: ContentType = resolvedContentType
                        override val contentLength: Long = objectLength

                        override fun readFrom(): ByteReadChannel {
                            val stream = appContext.contentResolver.openInputStream(contentUri)
                                ?: error("Não foi possível abrir o vídeo selecionado.")
                            return R2UploadProgressInputStream(stream, objectLength, onProgress)
                                .toByteReadChannel()
                        }
                    },
                )
            }
        }.getOrNull() ?: return null

        return target.playbackUrl.takeIf { upload.status.value in 200..299 }
    }

    suspend fun delete(path: String, bearerToken: String): Boolean {
        if (!configured || !handlesDelete("videos", path) || bearerToken.isBlank()) return false
        return runCatching {
            val response = client.post("$bridgeBaseUrl/r2-delete") {
                bearerAuth(bearerToken)
                header("Content-Type", "application/json")
                setBody(R2DeleteRequest(path))
            }
            response.status.value in 200..299 || response.status == HttpStatusCode.NotFound
        }.getOrDefault(false)
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "m4v", "mov", "webm", "mkv", "3gp", "3g2", "ts", "mts", "m2ts",
        )

        fun handlesUpload(bucket: String, contentType: String): Boolean =
            bucket == "videos" && contentType.lowercase().startsWith("video/")

        fun handlesDelete(bucket: String, path: String): Boolean {
            val extension = path.substringAfterLast('.', "").lowercase()
            return bucket == "videos" &&
                "/posts/" in path &&
                extension in VIDEO_EXTENSIONS
        }
    }
}
