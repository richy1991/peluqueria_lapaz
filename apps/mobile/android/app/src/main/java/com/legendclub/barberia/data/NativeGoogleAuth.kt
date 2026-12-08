package com.legendclub.barberia.data

import android.app.Activity
import android.content.MutableContextWrapper
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import java.security.MessageDigest
import java.security.SecureRandom

object NativeGoogleAuth {
    suspend fun signIn(activity: Activity) {
        val (nonce, providerNonce) = createNonce()
        val credentialManager = CredentialManager.create(activity)
        val mutableContext = MutableContextWrapper(activity)

        val token = try {
            getGoogleToken(
                credentialManager = credentialManager,
                context = mutableContext,
                authorizedOnly = true,
                nonce = providerNonce,
            )
        } catch (_: NoCredentialException) {
            getGoogleToken(
                credentialManager = credentialManager,
                context = mutableContext,
                authorizedOnly = false,
                nonce = providerNonce,
            )
        }

        SupabaseClientProvider.client.auth.signInWith(IDToken) {
            idToken = token
            provider = Google
            this.nonce = nonce
        }
    }

    private suspend fun getGoogleToken(
        credentialManager: CredentialManager,
        context: MutableContextWrapper,
        authorizedOnly: Boolean,
        nonce: String,
    ): String {
        val googleOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(authorizedOnly)
            .setServerClientId(com.legendclub.barberia.BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(authorizedOnly)
            .setNonce(nonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        val result = credentialManager.getCredential(context, request)
        val credential = result.credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            error("Google devolvió un tipo de credencial no compatible.")
        }
        return try {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (error: GoogleIdTokenParsingException) {
            throw IllegalStateException("No se pudo leer la cuenta de Google.", error)
        }
    }

    private fun createNonce(): Pair<String, String> {
        val random = ByteArray(32).also(SecureRandom()::nextBytes)
        val rawNonce = Base64.encodeToString(random, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        val hashed = MessageDigest.getInstance("SHA-256").digest(rawNonce.toByteArray(Charsets.UTF_8))
        val providerNonce = hashed.joinToString("") { byte -> "%02x".format(byte) }
        return rawNonce to providerNonce
    }
}
