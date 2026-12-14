package com.legendclub.barberia.data

import android.app.Activity
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom

object NativeGoogleAuth {
    suspend fun signIn(activity: Activity) {
        val (nonce, providerNonce) = createNonce()
        val credentialManager = CredentialManager.create(activity)
        val token = try {
            getGoogleToken(
                credentialManager = credentialManager,
                activity = activity,
                authorizedOnly = true,
                nonce = providerNonce,
            )
        } catch (_: NoCredentialException) {
            try {
                getGoogleToken(
                    credentialManager = credentialManager,
                    activity = activity,
                    authorizedOnly = false,
                    nonce = providerNonce,
                )
            } catch (_: NoCredentialException) {
                getExplicitGoogleToken(
                    credentialManager = credentialManager,
                    activity = activity,
                    nonce = providerNonce,
                )
            }
        }

        SupabaseClientProvider.client.auth.signInWith(IDToken) {
            idToken = token
            provider = Google
            this.nonce = nonce
        }
    }

    private suspend fun getGoogleToken(
        credentialManager: CredentialManager,
        activity: Activity,
        authorizedOnly: Boolean,
        nonce: String,
    ): String {
        val googleOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(authorizedOnly)
            .setServerClientId(com.legendclub.barberia.BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(false)
            .setNonce(nonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        val result = withContext(Dispatchers.Main) {
            credentialManager.getCredential(activity, request)
        }
        return result.credential.googleIdToken()
    }

    private suspend fun getExplicitGoogleToken(
        credentialManager: CredentialManager,
        activity: Activity,
        nonce: String,
    ): String {
        val googleOption = GetSignInWithGoogleOption.Builder(
            com.legendclub.barberia.BuildConfig.GOOGLE_WEB_CLIENT_ID,
        )
            .setNonce(nonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        val result = withContext(Dispatchers.Main) {
            credentialManager.getCredential(activity, request)
        }
        return result.credential.googleIdToken()
    }

    private fun androidx.credentials.Credential.googleIdToken(): String {
        val credential = this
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
