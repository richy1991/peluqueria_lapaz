package com.legendclub.barberia.feature.client

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Serializable
private data class ClientNotification(
    val id: String,
    val title: String,
    val body: String,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
private data class MarkNotificationRead(@SerialName("read_at") val readAt: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClientNotificationsScreen(onBack: () -> Unit) {
    val colors = LocalClubColors.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val userId = supabase.auth.currentSessionOrNull()?.user?.id.orEmpty()
    var notifications by androidx.compose.runtime.remember(userId) { mutableStateOf<List<ClientNotification>>(emptyList()) }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var busyId by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var isError by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        try {
            check(userId.isNotBlank()) { "Inicia sesión para consultar las notificaciones." }
            notifications = supabase.from("notifications").select(columns = Columns.list("id", "title", "body", "read_at", "created_at")) {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
                limit(50)
            }.decodeList<ClientNotification>()
            message = ""
            isError = false
        } catch (reason: Exception) {
            message = reason.message ?: "No se pudieron cargar tus avisos."
            isError = true
        } finally {
            loading = false
        }
    }

    fun markRead(item: ClientNotification) {
        if (item.readAt != null || userId.isBlank() || busyId.isNotBlank()) return
        busyId = item.id
        scope.launch {
            try {
                supabase.from("notifications").update(MarkNotificationRead(Instant.now().toString())) {
                    filter { eq("id", item.id); eq("user_id", userId) }
                }
                message = "Aviso marcado como leído."
                isError = false
                refreshKey++
            } catch (reason: Exception) {
                message = reason.message ?: "No se pudo actualizar el aviso."
                isError = true
            } finally {
                busyId = ""
            }
        }
    }

    fun markAllRead() {
        if (userId.isBlank() || busyId.isNotBlank()) return
        busyId = "mark-all"
        scope.launch {
            try {
                supabase.from("notifications").update(MarkNotificationRead(Instant.now().toString())) {
                    filter { eq("user_id", userId); exact("read_at", null) }
                }
                message = "Todas las notificaciones quedaron marcadas como leídas."
                isError = false
                refreshKey++
            } catch (reason: Exception) {
                message = reason.message ?: "No se pudieron marcar todas como leídas."
                isError = true
            } finally {
                busyId = ""
            }
        }
    }

    fun deleteAll() {
        if (userId.isBlank() || busyId.isNotBlank()) return
        confirmDelete = false
        busyId = "delete-all"
        scope.launch {
            try {
                supabase.from("notifications").delete {
                    filter { eq("user_id", userId) }
                }
                message = "Se eliminaron tus notificaciones."
                isError = false
                refreshKey++
            } catch (reason: Exception) {
                message = reason.message ?: "No se pudieron eliminar las notificaciones."
                isError = true
            } finally {
                busyId = ""
            }
        }
    }

    ClubBackdrop(floatingPageHeader = true) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            item { AppBackButton(onBack) }
            item { PageHeading("CENTRO DE AVISOS", "Notificaciones") }
            if (message.isNotBlank()) item { InlineNotice(message, success = !isError) }
            if (loading && notifications.isEmpty()) item { InlineNotice("Cargando tus avisos…", success = true) }
            if (!loading || notifications.isNotEmpty()) item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.Notifications, null, tint = colors.accent)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Avisos recientes", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Mantén presionado un aviso sin leer para marcarlo como leído.", color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                    if (notifications.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClubButton("Marcar todas", modifier = Modifier.weight(1f), secondary = true, enabled = busyId.isBlank(), loading = busyId == "mark-all", onClick = ::markAllRead)
                            ClubButton("Eliminar todas", modifier = Modifier.weight(1f), secondary = true, enabled = busyId.isBlank(), loading = busyId == "delete-all", onClick = { confirmDelete = true })
                        }
                        notifications.forEach { item ->
                            val unread = item.readAt == null
                            Surface(
                                modifier = Modifier.fillMaxWidth()
                                    .combinedClickable(
                                        enabled = unread && busyId.isBlank(),
                                        onClick = {},
                                        onLongClick = { markRead(item) },
                                    ),
                                shape = RoundedCornerShape(13.dp),
                                color = if (unread) colors.accentSoft else colors.glassRaised,
                            ) {
                                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(item.title, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                        Text(item.body, color = colors.muted, fontSize = 12.sp, lineHeight = 17.sp)
                                        Text(formatNotificationDate(item.createdAt), color = colors.muted, fontSize = 10.sp)
                                    }
                                    if (unread) androidx.compose.material3.IconButton(enabled = busyId.isBlank(), onClick = { markRead(item) }) {
                                        Icon(Icons.Default.MarkEmailRead, contentDescription = "Marcar como leído", tint = colors.accent)
                                    }
                                }
                            }
                        }
                    } else {
                        Text("No tienes avisos. Cuando haya novedades, aparecerán aquí.", color = colors.muted, fontSize = 12.sp)
                    }
                    if (isError) ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ })
                }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Eliminar notificaciones") },
        text = { Text("Se borrarán todas las notificaciones de tu cuenta y no se podrán recuperar.") },
        confirmButton = { TextButton(onClick = ::deleteAll) { Text("Eliminar todas") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}

private fun formatNotificationDate(value: String): String = runCatching {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale("es", "BO"))
        .withZone(ZoneId.of("America/La_Paz"))
        .format(Instant.parse(value))
}.getOrDefault(value)
