package com.legendclub.barberia.data

import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.legendclub.barberia.BuildConfig
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage

object SupabaseClientProvider {
    const val EXTRA_NOTIFICATION_ID = "legendclub.notification_id"
    const val EXTRA_FCM_NOTIFICATION_ID = "notification_id"
    private val mutableDeepLinks = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 1)
    val deepLinks = mutableDeepLinks.asSharedFlow()

    val client by lazy {
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        ) {
            install(Auth) {
                scheme = "legendclub"
                host = "auth"
                flowType = FlowType.PKCE
                alwaysAutoRefresh = true
            }
            install(Postgrest)
            install(Storage)
            install(Realtime)
        }
    }

    fun handleDeepLink(intent: Intent?) {
        if (intent?.data != null) {
            client.handleDeeplinks(intent)
            mutableDeepLinks.tryEmit(intent.data.toString())
        }
    }

    fun handleNotificationIntent(intent: Intent?) {
        val notificationId = intent?.getStringExtra(EXTRA_NOTIFICATION_ID)
            ?.takeIf(String::isNotBlank)
            ?: intent?.getStringExtra(EXTRA_FCM_NOTIFICATION_ID)?.takeIf(String::isNotBlank)
            ?: return
        val link = Uri.Builder()
            .scheme("legendclub")
            .authority("auth")
            .appendPath("notifications")
            .appendQueryParameter("notificationId", notificationId)
            .build()
        mutableDeepLinks.tryEmit(link.toString())
    }
}
