package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class AgeAccessStatus {
    AGE_UNVERIFIED,
    VERIFICATION_REQUIRED,
    RESTRICTED_UNDER_18,
    VERIFIED_18_PLUS;

    val socialFeaturesAllowed: Boolean
        get() = this == VERIFIED_18_PLUS

    companion object {
        fun fromWire(value: String?): AgeAccessStatus = when (value?.lowercase()) {
            "verified_18_plus" -> VERIFIED_18_PLUS
            "restricted_under_18" -> RESTRICTED_UNDER_18
            "verification_required" -> VERIFICATION_REQUIRED
            else -> AGE_UNVERIFIED
        }
    }
}

@Serializable
data class AgeAssuranceRow(
    @SerialName("user_id") val userId: String,
    @SerialName("declared_birth_date") val declaredBirthDate: String? = null,
    val status: String = "age_unverified",
    @SerialName("verification_provider") val verificationProvider: String? = null,
    @SerialName("verified_at") val verifiedAt: String? = null,
    @SerialName("last_checked_at") val lastCheckedAt: String? = null,
) {
    val accessStatus: AgeAccessStatus
        get() = AgeAccessStatus.fromWire(status)
}

@Serializable
data class PlayAgeSignalSubmission(
    val status: String,
    val installId: String? = null,
    val ageLower: Int? = null,
    val ageUpper: Int? = null,
    val ageRangeSource: Int? = null,
    val integrityToken: String? = null,
)

@Serializable
data class AgeAssuranceApiResponse(
    val ok: Boolean = false,
    val status: String = "age_unverified",
    val message: String? = null,
)
