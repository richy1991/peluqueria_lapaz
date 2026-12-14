package com.legendclub.barberia.feature.client

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.legendclub.barberia.MainActivity
import com.legendclub.barberia.R
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.PushTokenRepository
import com.legendclub.barberia.data.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import java.time.Instant

@Serializable
private data class IncomingAccountNotification(
    val id: String,
    val title: String? = null,
    val body: String? = null,
    val type: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
private data class NotificationRules(
    @SerialName("appointment_notifications") val appointmentNotifications: Boolean = true,
    @SerialName("promotion_notifications") val promotionNotifications: Boolean = true,
    @SerialName("chat_notifications") val chatNotifications: Boolean = true,
    @SerialName("system_notifications") val systemNotifications: Boolean = true,
    @SerialName("muted_all") val mutedAll: Boolean = false,
)

private val AccountRealtimeTables = setOf(
    "appointments",
    "barber_earnings",
    "barber_profiles",
    "business_hours",
    "business_settings",
    "customer_barber_loyalty_accounts",
    "discount_applications",
    "gallery_posts",
    "loyalty_transactions",
    "notifications",
    "notification_preferences",
    "payouts",
    "profiles",
    "product_reservations",
    "products",
    "sales",
    "services",
)
private val AccountNotificationJson = Json { ignoreUnknownKeys = true }

/** One account-scoped socket invalidates every cached screen and delivers account alerts. */
@Composable
fun AccountRealtimeListener(userId: String, barberAccount: Boolean) {
    val context = LocalContext.current.applicationContext
    val supabase = SupabaseClientProvider.client
    val lifecycleOwner = LocalLifecycleOwner.current
    val refreshRequests = remember(userId) { MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 1) }

    DisposableEffect(lifecycleOwner, userId) {
        var skipInitialStart = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                if (skipInitialStart) skipInitialStart = false
                else refreshRequests.tryEmit(Unit)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(userId, barberAccount) {
        if (userId.isBlank()) return@LaunchedEffect
        createAccountNotificationChannel(context)

        val notificationState = context.getSharedPreferences("account_realtime_notifications", Context.MODE_PRIVATE)
        val seenIdsKey = "seen_ids:$userId"
        val watermarkKey = "last_seen_at:$userId"
        val baselineKey = "baseline_initialized:$userId"
        val seenIds = LinkedHashSet(notificationState.getStringSet(seenIdsKey, mutableSetOf()).orEmpty())
        val notificationMutex = Mutex()
        var notificationWatermark = notificationState.getString(watermarkKey, null)
        var notificationBaselineLoaded = notificationState.getBoolean(baselineKey, false) ||
            notificationWatermark != null || seenIds.isNotEmpty()
        var retryDelay = 1_000L
        var hasEstablishedRealtimeConnection = false

        fun persistNotificationState() {
            notificationState.edit()
                .putStringSet(seenIdsKey, LinkedHashSet(seenIds))
                .putString(watermarkKey, notificationWatermark)
                .putBoolean(baselineKey, notificationBaselineLoaded)
                .apply()
        }

        fun markNotificationSeen(item: IncomingAccountNotification): Boolean {
            if (item.id.isBlank() || !seenIds.add(item.id)) return false
            while (seenIds.size > 300) seenIds.remove(seenIds.first())
            val itemTime = item.createdAt.toInstantOrNull()
            val currentTime = notificationWatermark.toInstantOrNull()
            if (itemTime != null && (currentTime == null || itemTime > currentTime)) {
                notificationWatermark = item.createdAt
            }
            notificationBaselineLoaded = true
            persistNotificationState()
            return true
        }

        suspend fun latestNotifications(): List<IncomingAccountNotification> =
            supabase.from("notifications").select(columns = Columns.list("id", "title", "body", "type", "created_at")) {
                filter { eq("user_id", userId) }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                limit(100)
            }.decodeList<IncomingAccountNotification>()

        suspend fun showNewNotification(item: IncomingAccountNotification) {
            val isNew = notificationMutex.withLock { markNotificationSeen(item) }
            if (!isNew || !notificationPermissionEnabled(context)) return
            if (PushTokenRepository.isRegisteredForUser(context, userId)) return

            val preferences = try {
                supabase.from("notification_preferences").select(columns = Columns.list(
                    "appointment_notifications", "promotion_notifications", "chat_notifications", "system_notifications", "muted_all",
                )) {
                    filter { eq("user_id", userId) }
                    limit(1)
                }.decodeList<NotificationRules>().firstOrNull() ?: NotificationRules()
            } catch (reason: kotlinx.coroutines.CancellationException) {
                throw reason
            } catch (_: Exception) {
                NotificationRules()
            }

            if (preferences.mutedAll || !notificationCategoryEnabled(item.type, preferences)) return
            displayAccountNotification(context, item, barberAccount)
        }

        suspend fun reconcileMissedNotifications() {
            val recent = try {
                latestNotifications().sortedBy { it.createdAt.toInstantOrNull() ?: Instant.MIN }
            } catch (reason: kotlinx.coroutines.CancellationException) {
                throw reason
            } catch (_: Exception) {
                return
            }

            val watermarkAtStart = notificationMutex.withLock { notificationWatermark.toInstantOrNull() }
            if (!notificationMutex.withLock { notificationBaselineLoaded }) {
                notificationMutex.withLock {
                    recent.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
                    while (seenIds.size > 300) seenIds.remove(seenIds.first())
                    notificationWatermark = recent.lastOrNull()?.createdAt
                    notificationBaselineLoaded = true
                    persistNotificationState()
                }
                return
            }

            recent.forEach { item ->
                val itemTime = item.createdAt.toInstantOrNull()
                if (watermarkAtStart == null || (itemTime != null && itemTime >= watermarkAtStart)) {
                    showNewNotification(item)
                }
            }

            notificationMutex.withLock {
                recent.forEach { item ->
                    if (item.id.isNotBlank()) seenIds.add(item.id)
                }
                while (seenIds.size > 300) seenIds.remove(seenIds.first())
                val latestTime = recent.lastOrNull()?.createdAt.toInstantOrNull()
                val currentTime = notificationWatermark.toInstantOrNull()
                if (latestTime != null && (currentTime == null || latestTime > currentTime)) {
                    notificationWatermark = recent.lastOrNull()?.createdAt
                }
                notificationBaselineLoaded = true
                persistNotificationState()
            }
        }

        if (!notificationBaselineLoaded) {
            try {
                val recent = latestNotifications()
                notificationMutex.withLock {
                    recent.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
                    while (seenIds.size > 300) seenIds.remove(seenIds.first())
                    notificationWatermark = recent.firstOrNull()?.createdAt
                    notificationBaselineLoaded = true
                    persistNotificationState()
                }
            } catch (reason: kotlinx.coroutines.CancellationException) {
                throw reason
            } catch (_: Exception) {
                // The initial sync runs again after the channel connects.
            }
        }

        while (currentCoroutineContext().isActive) {
            val channel = supabase.channel("account-realtime-$userId") {
                broadcast { replicationReady = true }
            }
            try {
                coroutineScope {
                    val replicationReady = CompletableDeferred<Unit>()
                    val collectors = AccountRealtimeTables.sorted().map { table ->
                        launch {
                            channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                                this.table = table
                            }.collect { change ->
                                ScreenSnapshotCache.invalidateUser(userId, table)
                                if (table == "notifications" && change is PostgresAction.Insert) {
                                    val item = runCatching {
                                        AccountNotificationJson.decodeFromJsonElement<IncomingAccountNotification>(change.record)
                                    }.getOrNull()
                                    if (item != null) showNewNotification(item)
                                }
                            }
                        }
                    }
                    val refreshCollector = launch {
                        refreshRequests.collect {
                            ScreenSnapshotCache.invalidateUser(userId)
                            reconcileMissedNotifications()
                        }
                    }
                    val connectionObserver = launch {
                        var wasConnected = false
                        supabase.realtime.status.collect { status ->
                            val value = status.toString().uppercase()
                            val connected = value.contains("CONNECTED") && !value.contains("DISCONNECTED")
                            if (connected && !wasConnected) {
                                if (hasEstablishedRealtimeConnection) {
                                    ScreenSnapshotCache.invalidateUser(userId)
                                }
                                hasEstablishedRealtimeConnection = true
                                reconcileMissedNotifications()
                            }
                            wasConnected = connected
                        }
                    }
                    val replicationObserver = launch {
                        channel.systemFlow().collect { message ->
                            if (message.status.equals("ok", ignoreCase = true)) {
                                replicationReady.complete(Unit)
                            }
                        }
                    }
                    try {
                        channel.subscribe(blockUntilSubscribed = true)
                        withTimeoutOrNull(5_000) { replicationReady.await() }
                        retryDelay = 1_000L
                        reconcileMissedNotifications()
                        awaitCancellation()
                    } finally {
                        replicationObserver.cancelAndJoin()
                        connectionObserver.cancelAndJoin()
                        refreshCollector.cancelAndJoin()
                        collectors.forEach { it.cancelAndJoin() }
                    }
                }
            } catch (reason: kotlinx.coroutines.CancellationException) {
                throw reason
            } catch (_: Exception) {
                // Keep local snapshots visible while retrying a failed subscription.
            } finally {
                runCatching { supabase.realtime.removeChannel(channel) }
            }
            delay(retryDelay)
            retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
        }
    }
}

private fun String?.toInstantOrNull(): Instant? = this?.let { runCatching { Instant.parse(it) }.getOrNull() }

private fun notificationCategoryEnabled(type: String?, preferences: NotificationRules): Boolean = when {
    type.isNullOrBlank() -> preferences.systemNotifications
    type.startsWith("appointment") -> preferences.appointmentNotifications
    type in setOf("promotion", "points", "reward") -> preferences.promotionNotifications
    type in setOf("chat", "message") -> preferences.chatNotifications
    else -> preferences.systemNotifications
}

private fun displayAccountNotification(context: Context, item: IncomingAccountNotification, barberAccount: Boolean) {
    displayNotification(
        context = context,
        title = item.title?.takeIf(String::isNotBlank)
            ?: if (barberAccount) "Avisos de peluquero" else "Novedades de LEGEND CLUB",
        body = item.body?.takeIf(String::isNotBlank) ?: "Tienes un nuevo aviso.",
        notificationId = item.id,
    )
}

internal fun displayPushNotification(context: Context, title: String, body: String, notificationId: String) {
    displayNotification(
        context = context,
        title = title.ifBlank { "Novedades de LEGEND CLUB" },
        body = body.ifBlank { "Tienes un nuevo aviso." },
        notificationId = notificationId,
    )
}

private fun displayNotification(context: Context, title: String, body: String, notificationId: String) {
    val androidNotificationId = notificationId.hashCode()
    val openInbox = Intent(context, MainActivity::class.java).apply {
        if (notificationId.isNotBlank()) putExtra(SupabaseClientProvider.EXTRA_NOTIFICATION_ID, notificationId)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
    val pendingIntent = PendingIntent.getActivity(
        context,
        androidNotificationId,
        openInbox,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, AccountNotificationChannelId)
    else Notification.Builder(context)
        .setPriority(Notification.PRIORITY_HIGH)
        .setVibrate(longArrayOf(0, 220, 120, 220))
        .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))

    val notification = builder
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(androidNotificationId, notification)
}
