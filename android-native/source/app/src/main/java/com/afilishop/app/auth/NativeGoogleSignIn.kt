package com.afilishop.app.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

internal data class NativeGoogleCredential(
    val idToken: String,
    val rawNonce: String,
)

/**
 * Login Google totalmente nativo.
 *
 * O Android exibe somente o seletor oficial de contas. O token retornado é
 * validado pelo mesmo Supabase da AfiliShop; nenhuma tela do site é aberta.
 */
internal class NativeGoogleSignIn(context: Context) {
    private val activityContext = context
    private val credentialManager = CredentialManager.create(context.applicationContext)
    private val secureRandom = SecureRandom()

    suspend fun signIn(webClientId: String): NativeGoogleCredential {
        val clientId = webClientId.trim()
        require(clientId.endsWith(".apps.googleusercontent.com")) {
            "Cliente Google nativo não configurado."
        }

        val rawNonce = newRawNonce()
        val hashedNonce = sha256Hex(rawNonce)
        val googleOption = GetSignInWithGoogleOption.Builder(
            serverClientId = clientId,
        )
            .setNonce(hashedNonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val credential = credentialManager.getCredential(
            context = activityContext,
            request = request,
        ).credential

        require(
            credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
        ) {
            "O Google devolveu uma credencial incompatível."
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        require(googleCredential.idToken.isNotBlank()) {
            "O Google não devolveu um token de identidade."
        }

        return NativeGoogleCredential(
            idToken = googleCredential.idToken,
            rawNonce = rawNonce,
        )
    }

    private fun newRawNonce(): String {
        val bytes = ByteArray(32).also(secureRandom::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
