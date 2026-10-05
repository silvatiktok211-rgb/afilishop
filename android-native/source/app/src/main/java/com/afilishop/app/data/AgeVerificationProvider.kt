package com.afilishop.app.data

import android.app.Activity
import android.content.Context
import android.util.Base64
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.PlayAgeSignalSubmission
import com.google.android.gms.tasks.Task
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/**
 * Age assurance is an access-control concern only. Results from this provider
 * must never be fed into recommendation, advertising or behavioral analytics.
 */
interface AgeVerificationProvider {
    suspend fun request(activity: Activity): Result<PlayAgeSignalSubmission>
}

/**
 * Production provider backed by Play Age Signals 0.0.4 and a Standard Play
 * Integrity token. The integrity request is bound to the exact age payload with
 * requestHash; the backend recomputes the same digest before it can grant 18+.
 */
class GooglePlayAgeVerificationProvider(
    context: Context,
) : AgeVerificationProvider {
    private val appContext = context.applicationContext
    private val ageSignalsManager = AgeSignalsManagerFactory.create(appContext)
    private val integrityManager = IntegrityManagerFactory.createStandard(appContext)

    @Volatile
    private var integrityProvider: StandardIntegrityManager.StandardIntegrityTokenProvider? = null

    override suspend fun request(activity: Activity): Result<PlayAgeSignalSubmission> = runCatching {
        val accessResult = ageSignalsManager.requestAgeSignalsAccess(
            AgeSignalsAccessRequest.builder()
                .setActivity(activity)
                .build(),
        ).await()

        val status = accessResult.ageSignalsStatus()
        when {
            status == statusConstant("NOT_SHARED") -> PlayAgeSignalSubmission(status = "not_shared")
            status == statusConstant("VERIFICATION_REQUIRED") ->
                PlayAgeSignalSubmission(status = "verification_required")
            status == statusConstant("SHARED") -> {
                val result = ageSignalsManager.checkAgeSignals(
                    AgeSignalsRequest.builder().build(),
                ).await()

                val unsigned = PlayAgeSignalSubmission(
                    status = "shared",
                    installId = result.installId(),
                    ageLower = result.ageLower(),
                    ageUpper = result.ageUpper(),
                    ageRangeSource = result.ageRangeSource(),
                )
                val requestHash = requestHash(unsigned)
                val token = integrityToken(requestHash)
                unsigned.copy(integrityToken = token)
            }
            else -> error("O Google Play não retornou um estado de idade reconhecido.")
        }
    }

    private suspend fun integrityToken(requestHash: String): String {
        val provider = integrityProvider ?: integrityManager.prepareIntegrityToken(
            StandardIntegrityManager.PrepareIntegrityTokenRequest.builder()
                .setCloudProjectNumber(BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER)
                .build(),
        ).await().also { integrityProvider = it }

        return provider.request(
            StandardIntegrityManager.StandardIntegrityTokenRequest.builder()
                .setRequestHash(requestHash)
                .build(),
        ).await().token()
    }

    /**
     * 0.0.4 added AgeSignalsStatus after the first reference pages were
     * published. Resolve the constant from either package location so the app
     * remains source-compatible with Google's generated annotation packaging.
     */
    private fun statusConstant(name: String): Int? {
        val candidates = listOf(
            "com.google.android.play.agesignals.AgeSignalsStatus",
            "com.google.android.play.agesignals.model.AgeSignalsStatus",
        )
        return candidates.firstNotNullOfOrNull { className ->
            runCatching {
                Class.forName(className).getField(name).getInt(null)
            }.getOrNull()
        }
    }

    companion object {
        /**
         * Canonical serialization shared with the backend. The integrity token
         * itself is intentionally excluded from the digest.
         */
        fun canonicalPayload(signal: PlayAgeSignalSubmission): String = listOf(
            "v1",
            signal.status.lowercase(),
            signal.installId.orEmpty(),
            signal.ageLower?.toString().orEmpty(),
            signal.ageUpper?.toString().orEmpty(),
            signal.ageRangeSource?.toString().orEmpty(),
        ).joinToString("|")

        fun requestHash(signal: PlayAgeSignalSubmission): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(canonicalPayload(signal).toByteArray(StandardCharsets.UTF_8))
            return Base64.encodeToString(
                digest,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
            )
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCoroutine { continuation ->
    addOnSuccessListener { value -> continuation.resume(value) }
    addOnFailureListener { error -> continuation.resumeWithException(error) }
    addOnCanceledListener {
        continuation.resumeWithException(IllegalStateException("Operação do Google Play cancelada."))
    }
}
