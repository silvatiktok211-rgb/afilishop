package com.afilishop.app.age

import com.afilishop.app.model.PlayAgeSignalSubmission

/**
 * Debug-only provider used by local/manual tests. This source set is not
 * packaged in release builds, so production cannot bypass Play Age Signals.
 */
class FakeAgeVerificationProvider(
    private val adult: Boolean,
) : AgeVerificationProvider {
    override fun request(
        onResult: (PlayAgeSignalSubmission) -> Unit,
        onError: (String) -> Unit,
    ) {
        onResult(
            PlayAgeSignalSubmission(
                status = "shared",
                installId = null,
                ageLower = if (adult) 18 else 16,
                ageUpper = if (adult) null else 17,
                ageRangeSource = null,
            ),
        )
    }
}
