package com.afilishop.app.auth

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.afilishop.app.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom

internal object NativeGoogleLogin {
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    internal fun challenge(nonce: String) =
        MessageDigest.getInstance("SHA-256").digest(nonce.toByteArray()).hex()

    // Account selection and consent belong to Google. Never cache the ID token.
    suspend fun choose(activity: Activity, exchange: suspend (String, String) -> Unit) {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        check(clientId.isNotBlank())
        val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()
        val option = GetSignInWithGoogleOption.Builder(clientId)
            .setNonce(challenge(nonce))
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity)
            .getCredential(context = activity, request = request).credential
        check(credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        check(token.isNotBlank())
        exchange(token, nonce)
    }
}
