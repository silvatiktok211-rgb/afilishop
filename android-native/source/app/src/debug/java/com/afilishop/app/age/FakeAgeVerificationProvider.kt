package com.afilishop.app.age

import com.afilishop.app.model.PlayAgeSignalSubmission

enum class FakeAgeBand {
    UNDER_13,
    TEEN_13_17,
    ADULT_18_PLUS,
}

/**
 * Debug/test-only provider. The running debug app is wired to the real provider;
 * this fake exists only for explicit tests and is never packaged as a release
 * bypass.
 */
class FakeAgeVerificationProvider(
    private val band: FakeAgeBand,
) : AgeVerificationProvider {
    constructor(adult: Boolean) : this(
        if (adult) FakeAgeBand.ADULT_18_PLUS else FakeAgeBand.TEEN_13_17,
    )

    override fun request(
        onResult: (PlayAgeSignalSubmission) -> Unit,
        onError: (String) -> Unit,
    ) {
        val range = when (band) {
            FakeAgeBand.UNDER_13 -> 0 to 12
            FakeAgeBand.TEEN_13_17 -> 13 to 17
            FakeAgeBand.ADULT_18_PLUS -> 18 to null
        }
        onResult(
            PlayAgeSignalSubmission(
                status = "shared",
                installId = null,
                ageLower = range.first,
                ageUpper = range.second,
                ageRangeSource = null,
            ),
        )
    }
}
