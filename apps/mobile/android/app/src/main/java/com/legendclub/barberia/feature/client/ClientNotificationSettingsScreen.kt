package com.legendclub.barberia.feature.client

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import com.legendclub.barberia.ui.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.AppBackButton
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal const val AccountNotificationChannelId = "account-updates-v3"

@Serializable
private data class NotificationPreferences(
    @SerialName("user_id") val userId: String,
    @SerialName("appointment_notifications") val appointmentNotifications: Boolean = true,
    @SerialName("promotion_notifications") val promotionNotifications: Boolean = true,
    @SerialName("chat_notifications") val chatNotifications: Boolean = true,
    @SerialName("system_notifications") val systemNotifications: Boolean = true,
    @SerialName("muted_all") val mutedAll: Boolean = false,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Composable
fun ClientNotificationSettingsScreen(onBack: () -> Unit, accountLabel: String = "CUENTA PERSONAL") {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val userId = supabase.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val snapshotKey = remember(userId, accountLabel) {
        ScreenSnapshotCache.key(if (accountLabel == "CUENTA DE PELUQUERO") "barber-notification-settings" else "client-notification-settings", userId)
    }
    var preferences by remember(userId) { mutableStateOf(NotificationPreferences(userId)) }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var permissionEnabled by remember { mutableStateOf<Boolean?>(null) }
    var message by rememberSaveable { mutableStateOf("") }
    var messageIsError by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable { mutableStateOf(0) }

    fun refreshDevicePermission() {
        permissionEnabled = notificationPermissionEnabled(context)
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshDevicePermission()
        message = if (granted) "Las notificaciones están activas en este teléfono."
        else "Activa las notificaciones en los ajustes del teléfono y vuelve a esta pantalla."
        messageIsError = !granted
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshDevicePermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(userId) {
        ScreenSnapshotCache.tableChanges(userId).collect { table ->
            if (table == null || table == "notification_preferences") refreshKey++
        }
    }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        message = ""
        try {
            check(userId.isNotBlank()) { "Inicia sesión para configurar tus notificaciones." }
            preferences = supabase.from("notification_preferences").select(columns = Columns.list(
                "user_id", "appointment_notifications", "promotion_notifications", "chat_notifications", "system_notifications", "muted_all",
            )) {
                filter { eq("user_id", userId) }
                limit(1)
            }.decodeList<NotificationPreferences>().firstOrNull() ?: NotificationPreferences(userId)
            messageIsError = false
        } catch (reason: Exception) {
            message = reason.message ?: "No se pudieron cargar tus preferencias."
            messageIsError = true
        } finally {
            loading = false
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        }
    }

    fun openSystemSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                if (Build.VERSION.SDK_INT >= 26) putExtra(Settings.EXTRA_CHANNEL_ID, AccountNotificationChannelId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun enableDeviceNotifications() {
        createAccountNotificationChannel(context)
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (notificationPermissionEnabled(context)) {
            permissionEnabled = true
            message = "Las notificaciones están activas en este teléfono."
            messageIsError = false
        } else {
            openSystemSettings()
            message = "Activa las notificaciones en los ajustes del teléfono y vuelve a esta pantalla."
            messageIsError = false
        }
    }

    fun toggleDeviceNotifications(enabled: Boolean) {
        if (enabled) enableDeviceNotifications()
        else {
            message = "Android no permite quitar este permiso desde la app. Abre los ajustes del teléfono para desactivarlo."
            messageIsError = false
            openSystemSettings()
        }
    }

    fun savePreferences() {
        if (userId.isBlank() || busy) return
        busy = true
        scope.launch {
            try {
                supabase.from("notification_preferences").upsert(
                    preferences.copy(systemNotifications = true, updatedAt = java.time.Instant.now().toString()),
                )
                preferences = preferences.copy(systemNotifications = true)
                message = "Preferencias guardadas."
                messageIsError = false
            } catch (reason: Exception) {
                message = reason.message ?: "No se pudieron guardar tus preferencias."
                messageIsError = true
            } finally {
                busy = false
            }
        }
    }

    val deviceSoundEnabled = permissionEnabled == true
    ClubBackdrop(floatingPageHeader = true) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            item { AppBackButton(onBack) }
            item { PageHeading(accountLabel, "Configuración de avisos") }
            if (message.isNotBlank()) item {
                InlineNotice(
                    message,
                    success = !messageIsError,
                    dismissAfterMillis = if (messageIsError) 5_000 else 2_000,
                    onDismiss = { message = "" },
                )
            }
            if (loading) item { InlineNotice("Cargando tus preferencias…", success = true) }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.NotificationsActive, null, tint = colors.accent)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Sonido en este teléfono", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Los avisos nuevos pueden sonar mientras usas la app. El teléfono debe permitir sus notificaciones.", color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                    SettingsSwitchRow(
                        label = "Notificaciones de este teléfono",
                        description = when (permissionEnabled) {
                            null -> "Consultando permiso…"
                            true -> "Permitidas en los ajustes del teléfono"
                            false -> "Desactivadas en los ajustes del teléfono"
                        },
                        checked = deviceSoundEnabled,
                        enabled = !busy && permissionEnabled != null,
                        onCheckedChange = ::toggleDeviceNotifications,
                    )
                    if (permissionEnabled == false) ClubButton("Consultar o solicitar permiso", secondary = true, onClick = ::enableDeviceNotifications)
                }
            }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.Notifications, null, tint = colors.accent)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Tipos de avisos", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Elige qué novedades quieres recibir.", color = colors.muted, fontSize = 11.sp)
                        }
                    }
                    SettingsSwitchRow("Avisos de citas", checked = preferences.appointmentNotifications, enabled = !busy) {
                        preferences = preferences.copy(appointmentNotifications = it)
                    }
                    SettingsSwitchRow("Promociones y puntos", checked = preferences.promotionNotifications, enabled = !busy) {
                        preferences = preferences.copy(promotionNotifications = it)
                    }
                    SettingsSwitchRow("Mensajes internos", checked = preferences.chatNotifications, enabled = !busy) {
                        preferences = preferences.copy(chatNotifications = it)
                    }
                    SettingsSwitchRow("Silenciar todos los avisos", checked = preferences.mutedAll, enabled = !busy) {
                        preferences = preferences.copy(mutedAll = it)
                    }
                    ClubButton("Guardar preferencias", loading = busy, enabled = !loading, onClick = ::savePreferences)
                }
            }
            if (messageIsError) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    description: String? = null,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (description != null) Text(description, color = colors.muted, fontSize = 10.sp, lineHeight = 15.sp)
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

internal fun notificationPermissionEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return manager.areNotificationsEnabled()
}

internal fun createAccountNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < 26) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val audioAttributes = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    val channel = NotificationChannel(AccountNotificationChannelId, "Avisos de LEGEND CLUB", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Reservas, mensajes, puntos y novedades con un tono breve y suave."
        enableVibration(true)
        vibrationPattern = longArrayOf(0, 90)
        setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE)
        setSound(android.net.Uri.parse("android.resource://${context.packageName}/raw/legend_notification"), audioAttributes)
    }
    manager.createNotificationChannel(channel)
}
