package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class AgeAccessStatus {
    AGE_UNVERIFIED,
    VERIFICATION_REQUIRED,
    RESTRICTED_UNDER_18,
    VERIFIED_18_PLUS,
    SELF_DECLARED,
    DOCUMENT_VERIFIED,
    BANNED_UNDERAGE;

    val socialFeaturesAllowed: Boolean
        get() = this in setOf(VERIFIED_18_PLUS, SELF_DECLARED, DOCUMENT_VERIFIED)

    companion object {
        fun fromWire(value: String?): AgeAccessStatus = when (value?.lowercase()) {
            "verified_18_plus" -> VERIFIED_18_PLUS
            "restricted_under_18" -> RESTRICTED_UNDER_18
            "verification_required" -> VERIFICATION_REQUIRED
            "under_review" -> VERIFICATION_REQUIRED
            "self_declared" -> SELF_DECLARED
            "document_verified" -> DOCUMENT_VERIFIED
            "banned_underage" -> BANNED_UNDERAGE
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
    VERIFIED_18_PLUS,
    NORMAL_ACCESS;

    companion object {
        fun from(row: AgeAssuranceRow?, checking: Boolean = false): AgeCheckState {
            if (checking) return CHECKING
            if (row?.loadError == true) return CHECKING
            if (row == null || row.declaredBirthDate.isNullOrBlank()) return NEEDS_BIRTH_DATE
            // A staged policy is a configuration state, never a request for paid KYC.
            if (row.contractVersion == 1 && !row.progressiveEnabled) return CHECKING
            if (row.progressiveEnabled) return when (row.ageVerificationStatus) {
                "banned_underage" -> RESTRICTED_UNDER_13
                "under_review" -> if (row.socialAllowed == true) NORMAL_ACCESS else VERIFICATION_REQUIRED
                "self_declared", "document_verified" -> if (row.socialAllowed == true) NORMAL_ACCESS else CHECKING
                else -> NEEDS_BIRTH_DATE
            }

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
    @SerialName("enabled") val progressiveEnabled: Boolean = false,
    @SerialName("contract_version") val contractVersion: Int = 0,
    @SerialName("age_verification_status") val ageVerificationStatus: String? = null,
    @SerialName("social_allowed") val socialAllowed: Boolean? = null,
    @SerialName("adult_allowed") val adultAllowed: Boolean? = null,
    @SerialName("read_allowed") val readAllowed: Boolean? = null,
    @SerialName("review_id") val reviewId: String? = null,
    @SerialName("review_expired") val reviewExpired: Boolean = false,
    @SerialName("age_verified_at") val ageVerifiedAt: String? = null,
    @SerialName("suspicion_score") val suspicionScore: Int = 0,
    val loadError: Boolean = false,
) {
    val accessStatus: AgeAccessStatus
        get() = if (!progressiveEnabled) AgeAccessStatus.fromWire(status) else when {
            ageVerificationStatus == "banned_underage" -> AgeAccessStatus.BANNED_UNDERAGE
            ageVerificationStatus == "pending_birth_date" -> AgeAccessStatus.AGE_UNVERIFIED
            socialAllowed != true -> AgeAccessStatus.VERIFICATION_REQUIRED
            ageVerificationStatus == "document_verified" -> AgeAccessStatus.DOCUMENT_VERIFIED
            else -> AgeAccessStatus.SELF_DECLARED
        }

    val adultFeaturesAllowed: Boolean
        get() = if (progressiveEnabled) adultAllowed == true else accessStatus == AgeAccessStatus.VERIFIED_18_PLUS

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
    @SerialName("review_id") val reviewId: String? = null,
    val error: String? = null,
)


