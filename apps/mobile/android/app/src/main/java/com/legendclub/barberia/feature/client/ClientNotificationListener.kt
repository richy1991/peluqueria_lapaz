package com.legendclub.barberia.feature.client

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.legendclub.barberia.MainActivity
import com.legendclub.barberia.R
import com.legendclub.barberia.data.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
private data class IncomingClientNotification(
    val id: String,
    val title: String? = null,
    val body: String? = null,
    val type: String? = null,
)

@Serializable
private data class ExistingNotificationId(val id: String)

@Serializable
private data class NotificationRules(
    @SerialName("appointment_notifications") val appointmentNotifications: Boolean = true,
    @SerialName("promotion_notifications") val promotionNotifications: Boolean = true,
    @SerialName("chat_notifications") val chatNotifications: Boolean = true,
    @SerialName("system_notifications") val systemNotifications: Boolean = true,
    @SerialName("muted_all") val mutedAll: Boolean = false,
)

@Composable
fun ClientNotificationListener(userId: String) {
    val context = LocalContext.current.applicationContext
    val supabase = SupabaseClientProvider.client

    LaunchedEffect(userId) {
        if (userId.isBlank()) return@LaunchedEffect
        createClientNotificationChannel(context)
        val channel = supabase.channel("client-notifications-$userId")
        val changes = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "notifications"
            filter { eq("user_id", userId) }
        }
        val seenIds = mutableSetOf<String>()

        try {
            runCatching {
                seenIds += supabase.from("notifications").select(columns = Columns.list("id")) {
                    filter { eq("user_id", userId) }
                    order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                    limit(100)
                }.decodeList<ExistingNotificationId>().map { it.id }
            }

            channel.subscribe()
            changes.collect { change ->
                val item = runCatching { Json { ignoreUnknownKeys = true }.decodeFromJsonElement<IncomingClientNotification>(change.record) }.getOrNull()
                    ?: return@collect
                if (item.id.isBlank() || !seenIds.add(item.id) || !notificationPermissionEnabled(context)) return@collect

                val preferences = runCatching {
                    supabase.from("notification_preferences").select(columns = Columns.list(
                        "appointment_notifications", "promotion_notifications", "chat_notifications", "system_notifications", "muted_all",
                    )) {
                        filter { eq("user_id", userId) }
                        limit(1)
                    }.decodeList<NotificationRules>().firstOrNull() ?: NotificationRules()
                }.getOrDefault(NotificationRules())

                if (preferences.mutedAll || !notificationCategoryEnabled(item.type, preferences)) return@collect
                displayClientNotification(context, item)
            }
        } catch (_: Exception) {
            // Realtime may be temporarily unavailable; the in-app inbox remains available.
        } finally {
            runCatching { supabase.realtime.removeChannel(channel) }
        }
    }
}

private fun notificationCategoryEnabled(type: String?, preferences: NotificationRules): Boolean = when {
    type.isNullOrBlank() -> preferences.systemNotifications
    type.startsWith("appointment") -> preferences.appointmentNotifications
    type in setOf("promotion", "points", "reward") -> preferences.promotionNotifications
    type in setOf("chat", "message") -> preferences.chatNotifications
    else -> preferences.systemNotifications
}

private fun displayClientNotification(context: Context, item: IncomingClientNotification) {
    val notificationId = item.id.hashCode()
    val openInbox = Intent(context, MainActivity::class.java).apply {
        putExtra(SupabaseClientProvider.EXTRA_NOTIFICATION_ID, item.id)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
    val pendingIntent = PendingIntent.getActivity(
        context,
        notificationId,
        openInbox,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, ClientNotificationChannelId)
    else Notification.Builder(context)
        .setPriority(Notification.PRIORITY_HIGH)
        .setVibrate(longArrayOf(0, 220, 120, 220))
        .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))

    val notification = builder
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(item.title?.takeIf(String::isNotBlank) ?: "Novedades de LEGEND CLUB")
        .setContentText(item.body?.takeIf(String::isNotBlank) ?: "Tienes un nuevo aviso.")
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(notificationId, notification)
}
