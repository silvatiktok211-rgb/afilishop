package com.afilishop.app.age

import android.app.Activity
import android.util.Base64
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.PlayAgeSignalSubmission
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

interface AgeVerificationProvider {
    fun request(
        onResult: (PlayAgeSignalSubmission) -> Unit,
        onError: (String) -> Unit,
    )
}

/**
 * Production age-assurance provider.
 *
 * Play Age Signals are used only to decide 18+ access. A SHARED response is
 * bound to a Standard Play Integrity token before the backend can grant adult
 * access. No age signal is sent to recommendation, ads or behavioral analytics.
 */
class GooglePlayAgeVerificationProvider(
    private val activity: Activity,
) : AgeVerificationProvider {
    private val manager by lazy {
        AgeSignalsManagerFactory.create(activity.applicationContext)
    }
    private val integrityManager by lazy {
        IntegrityManagerFactory.createStandard(activity.applicationContext)
    }

    @Volatile
    private var integrityProvider: StandardIntegrityManager.StandardIntegrityTokenProvider? = null

    override fun request(
        onResult: (PlayAgeSignalSubmission) -> Unit,
        onError: (String) -> Unit,
    ) {
        val accessRequest = AgeSignalsAccessRequest.builder()
            .setActivity(activity)
            .build()

        manager.requestAgeSignalsAccess(accessRequest)
            .addOnSuccessListener { access ->
                when (access.ageSignalsStatus()) {
                    AgeSignalsStatus.SHARED -> retrieveSharedSignals(onResult, onError)

                    AgeSignalsStatus.VERIFICATION_REQUIRED -> {
                        onResult(
                            PlayAgeSignalSubmission(
                                status = "verification_required",
                            ),
                        )
                    }

                    AgeSignalsStatus.NOT_SHARED -> {
                        onResult(
                            PlayAgeSignalSubmission(
                                status = "not_shared",
                            ),
                        )
                    }

                    else -> onError(
                        "O Google Play não retornou um estado de idade reconhecido.",
                    )
                }
            }
            .addOnFailureListener {
                onError("Não foi possível consultar a verificação de idade do Google Play agora.")
            }
    }

    private fun retrieveSharedSignals(
        onResult: (PlayAgeSignalSubmission) -> Unit,
        onError: (String) -> Unit,
    ) {
        manager.checkAgeSignals(AgeSignalsRequest.builder().build())
            .addOnSuccessListener { result ->
                val unsigned = PlayAgeSignalSubmission(
                    status = "shared",
                    // The Play install identifier is not needed for AfiliShop's
                    // 18+ decision and is deliberately not collected.
                    installId = null,
                    ageLower = result.ageLower(),
                    ageUpper = result.ageUpper(),
                    ageRangeSource = result.ageRangeSource(),
                )
                requestIntegrityToken(
                    requestHash = requestHash(unsigned),
                    onSuccess = { token ->
                        onResult(unsigned.copy(integrityToken = token))
                    },
                    onError = onError,
                )
            }
            .addOnFailureListener {
                onError("Não foi possível confirmar sua idade pelo Google Play agora.")
            }
    }

    private fun requestIntegrityToken(
        requestHash: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        val cached = integrityProvider
        if (cached != null) {
            requestToken(cached, requestHash, onSuccess, onError)
            return
        }

        integrityManager.prepareIntegrityToken(
            StandardIntegrityManager.PrepareIntegrityTokenRequest.builder()
                .setCloudProjectNumber(BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER)
                .build(),
        )
            .addOnSuccessListener { provider ->
                integrityProvider = provider
                requestToken(provider, requestHash, onSuccess, onError)
            }
            .addOnFailureListener {
                onError("Não foi possível validar a versão segura do AfiliShop pelo Google Play.")
            }
    }

    private fun requestToken(
        provider: StandardIntegrityManager.StandardIntegrityTokenProvider,
        requestHash: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        provider.request(
            StandardIntegrityManager.StandardIntegrityTokenRequest.builder()
                .setRequestHash(requestHash)
                .build(),
        )
            .addOnSuccessListener { token -> onSuccess(token.token()) }
            .addOnFailureListener {
                // A prepared provider can become stale. Clear it so a retry
                // performs a new warm-up instead of repeatedly using it.
                integrityProvider = null
                onError("Não foi possível validar a integridade do aplicativo agora.")
            }
    }

    private fun canonicalPayload(signal: PlayAgeSignalSubmission): String = listOf(
        "v1",
        signal.status.lowercase(),
        signal.installId.orEmpty(),
        signal.ageLower?.toString().orEmpty(),
        signal.ageUpper?.toString().orEmpty(),
        signal.ageRangeSource?.toString().orEmpty(),
    ).joinToString("|")

    private fun requestHash(signal: PlayAgeSignalSubmission): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalPayload(signal).toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }
}
