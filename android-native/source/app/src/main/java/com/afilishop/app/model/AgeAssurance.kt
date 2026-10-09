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

enum class AgeBand {
    UNKNOWN,
    UNDER_13,
    TEEN_13_17,
    ADULT_18_PLUS;

    companion object {
        fun fromWire(value: String?): AgeBand = when (value?.lowercase()) {
            "under_13" -> UNDER_13
            "teen_13_17" -> TEEN_13_17
            "adult_18_plus" -> ADULT_18_PLUS
            else -> UNKNOWN
        }
    }
}

enum class AgeCheckState {
    CHECKING,
    NEEDS_BIRTH_DATE,
    NEEDS_PLAY_VERIFICATION,
    VERIFICATION_REQUIRED,
    RESTRICTED_UNDER_13,
    RESTRICTED_13_17,
    RESTRICTED_UNDER_18,
    VERIFIED_18_PLUS;

    companion object {
        fun from(row: AgeAssuranceRow?, checking: Boolean = false): AgeCheckState {
            if (checking) return CHECKING
            if (row == null || row.declaredBirthDate.isNullOrBlank()) return NEEDS_BIRTH_DATE

            val band = row.ageBand
            val access = row.accessStatus
            return when {
                band == AgeBand.UNDER_13 -> RESTRICTED_UNDER_13
                band == AgeBand.TEEN_13_17 -> RESTRICTED_13_17
                access == AgeAccessStatus.RESTRICTED_UNDER_18 -> RESTRICTED_UNDER_18
                access == AgeAccessStatus.VERIFIED_18_PLUS -> VERIFIED_18_PLUS
                access == AgeAccessStatus.VERIFICATION_REQUIRED -> VERIFICATION_REQUIRED
                else -> NEEDS_PLAY_VERIFICATION
            }
        }
    }
}

@Serializable
data class AgeAssuranceRow(
    @SerialName("user_id") val userId: String,
    @SerialName("declared_birth_date") val declaredBirthDate: String? = null,
    val status: String = "age_unverified",
    @SerialName("age_band") val ageBandWire: String? = null,
    @SerialName("verification_provider") val verificationProvider: String? = null,
    @SerialName("verified_at") val verifiedAt: String? = null,
    @SerialName("last_checked_at") val lastCheckedAt: String? = null,
) {
    val accessStatus: AgeAccessStatus
        get() = AgeAccessStatus.fromWire(status)

    val ageBand: AgeBand
        get() = AgeBand.fromWire(ageBandWire)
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
    val ageBand: String? = null,
)


@Serializable
data class DiditSessionResponse(
    val ok: Boolean = false,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("session_token") val sessionToken: String? = null,
    val status: String? = null,
    @SerialName("already_verified") val alreadyVerified: Boolean = false,
    val error: String? = null,
)
