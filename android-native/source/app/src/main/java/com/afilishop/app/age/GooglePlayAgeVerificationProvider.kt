package com.afilishop.app.age

import android.app.Activity
import com.afilishop.app.model.PlayAgeSignalSubmission
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.model.AgeSignalsStatus

interface AgeVerificationProvider {
    fun request(
        onResult: (PlayAgeSignalSubmission) -> Unit,
        onError: (String) -> Unit,
    )
}

/**
 * Production age-assurance provider.
 *
 * Play data is used only to decide 18+ access. It is never forwarded to
 * recommendation, advertising or analytics. The raw Play install id is not
 * collected here.
 */
class GooglePlayAgeVerificationProvider(
    private val activity: Activity,
) : AgeVerificationProvider {
    private val manager by lazy {
        AgeSignalsManagerFactory.create(activity.applicationContext)
    }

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
                    AgeSignalsStatus.SHARED -> {
                        manager.checkAgeSignals(AgeSignalsRequest.builder().build())
                            .addOnSuccessListener { result ->
                                onResult(
                                    PlayAgeSignalSubmission(
                                        status = "shared",
                                        installId = null,
                                        ageLower = result.ageLower(),
                                        ageUpper = result.ageUpper(),
                                        ageRangeSource = result.ageRangeSource(),
                                    ),
                                )
                            }
                            .addOnFailureListener {
                                onError("Não foi possível confirmar sua idade pelo Google Play agora.")
                            }
                    }

                    AgeSignalsStatus.VERIFICATION_REQUIRED -> {
                        onResult(
                            PlayAgeSignalSubmission(
                                status = "verification_required",
                                installId = null,
                            ),
                        )
                    }

                    else -> {
                        onResult(
                            PlayAgeSignalSubmission(
                                status = "not_shared",
                                installId = null,
                            ),
                        )
                    }
                }
            }
            .addOnFailureListener {
                onError("Não foi possível consultar a verificação de idade do Google Play agora.")
            }
    }
}
