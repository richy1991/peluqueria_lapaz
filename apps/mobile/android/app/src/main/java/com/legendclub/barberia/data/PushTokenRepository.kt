package com.legendclub.barberia.data

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object PushTokenRepository {
    private const val PreferencesName = "legend_club_fcm"
    private const val FcmTokenKey = "fcm_token"
    private const val RegisteredUserIdKey = "registered_user_id"
    private const val Tag = "LegendClubPush"

    @Serializable
    private data class TokenArguments(
        @SerialName("p_token") val token: String,
    )

    suspend fun registerForCurrentUser(context: Context, expectedUserId: String) {
        val client = SupabaseClientProvider.client
        val userId = client.auth.currentSessionOrNull()?.user?.id ?: return
        if (userId != expectedUserId) return

        val token = FirebaseMessaging.getInstance().getToken().awaitResult()
        registerToken(context, userId, token)
    }

    suspend fun registerRefreshedToken(context: Context, token: String) {
        val userId = SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id ?: return
        registerToken(context, userId, token)
    }

    fun isRegisteredForUser(context: Context, userId: String): Boolean =
        context.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)
            .getString(RegisteredUserIdKey, null) == userId

    suspend fun signOut(context: Context) {
        val client = SupabaseClientProvider.client
        val userId = client.auth.currentSessionOrNull()?.user?.id
        val preferences = context.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)

        if (!userId.isNullOrBlank()) {
            try {
                val token = preferences.getString(FcmTokenKey, null)
                    ?: FirebaseMessaging.getInstance().getToken().awaitResult()
                if (!token.isNullOrBlank()) {
                    client.postgrest.rpc("unregister_device_push_token", TokenArguments(token))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (reason: Exception) {
                Log.w(Tag, "Could not unregister this device before sign out.", reason)
            }
        }

        preferences.edit().remove(RegisteredUserIdKey).apply()
        client.auth.signOut()
    }

    private suspend fun registerToken(context: Context, userId: String, token: String) {
        if (token.isBlank()) return

        val client = SupabaseClientProvider.client
        if (client.auth.currentSessionOrNull()?.user?.id != userId) return

        client.postgrest.rpc("register_device_push_token", TokenArguments(token))
        context.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)
            .edit()
            .putString(FcmTokenKey, token)
            .putString(RegisteredUserIdKey, userId)
            .apply()
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener { reason ->
            if (continuation.isActive) continuation.resumeWithException(reason)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.cancel()
        }
    }
}
