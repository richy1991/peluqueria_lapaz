package com.legendclub.barberia.feature.client

import com.legendclub.barberia.ui.components.clubGlassContainerBorder
import com.legendclub.barberia.ui.components.clubGlassContainerColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.DeleteOutline
import com.legendclub.barberia.ui.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.AppBackButton
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubCascadeItem
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.LiquidGlassAlertDialog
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
fun ClientNotificationsScreen(onBack: () -> Unit, accountLabel: String = "CUENTA PERSONAL") {
    val colors = LocalClubColors.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val userId = supabase.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val snapshotKey = remember(userId, accountLabel) {
        ScreenSnapshotCache.key(if (accountLabel == "CUENTA DE PELUQUERO") "barber-notifications" else "client-notifications", userId)
    }
    var notifications by androidx.compose.runtime.remember(userId) { mutableStateOf<List<ClientNotification>>(emptyList()) }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var busyId by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var isError by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var selectedIds by androidx.compose.runtime.remember(userId) { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var deleteEverything by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(userId) {
        ScreenSnapshotCache.tableChanges(userId).collect { table ->
            if (table == null || table == "notifications") refreshKey++
        }
    }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        try {
            check(userId.isNotBlank()) { "Inicia sesión para consultar las notificaciones." }
            notifications = supabase.from("notifications").select(columns = Columns.list("id", "title", "body", "read_at", "created_at")) {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
                limit(100)
            }.decodeList<ClientNotification>()
            selectedIds = selectedIds.intersect(notifications.mapTo(mutableSetOf()) { it.id })
            message = ""
            isError = false
        } catch (reason: Exception) {
            message = reason.message ?: "No se pudieron cargar tus avisos."
            isError = true
        } finally {
            loading = false
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        }
    }

    fun markRead(item: ClientNotification) {
        if (item.readAt != null || userId.isBlank() || busyId.isNotBlank()) return
        busyId = "read:${item.id}"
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

    fun deleteOne(item: ClientNotification) {
        if (userId.isBlank() || busyId.isNotBlank()) return
        busyId = "delete:${item.id}"
        scope.launch {
            try {
                supabase.from("notifications").delete {
                    filter { eq("id", item.id); eq("user_id", userId) }
                }
                notifications = notifications.filterNot { it.id == item.id }
                selectedIds -= item.id
                message = "Aviso eliminado."
                isError = false
            } catch (reason: Exception) {
                message = reason.message ?: "No se pudo eliminar el aviso."
                isError = true
            } finally {
                busyId = ""
            }
        }
    }

    fun deleteConfirmed() {
        if (userId.isBlank() || busyId.isNotBlank()) return
        val idsToDelete = selectedIds.toSet()
        val deletingEverything = deleteEverything
        busyId = "delete"
        scope.launch {
            try {
                supabase.from("notifications").delete {
                    filter {
                        eq("user_id", userId)
                        if (!deletingEverything && idsToDelete.isNotEmpty()) isIn("id", idsToDelete.toList())
                    }
                }
                notifications = if (deletingEverything) emptyList() else notifications.filterNot { it.id in idsToDelete }
                selectedIds = emptySet()
                confirmDelete = false
                message = if (deletingEverything) "Se eliminaron todas tus notificaciones." else "Se eliminaron ${idsToDelete.size} avisos."
                isError = false
                deleteEverything = false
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
            if (message.isNotBlank()) item {
                InlineNotice(
                    message,
                    success = !isError,
                    dismissAfterMillis = if (isError) 5_000 else 2_000,
                    onDismiss = { message = "" },
                )
            }
            if (loading && notifications.isEmpty()) item { InlineNotice("Cargando tus avisos…", success = true) }
            if (!loading || notifications.isNotEmpty()) {
                item {
                    GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Default.Notifications, null, tint = colors.accent)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Avisos recientes", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (selectedIds.isEmpty()) "Mantén presionado un aviso para seleccionarlo."
                                        else "${selectedIds.size} seleccionados · toca otros para agregarlos.",
                                        color = colors.muted,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                    )
                                }
                            }
                            if (notifications.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (selectedIds.isNotEmpty()) {
                                        TextButton(modifier = Modifier.weight(1f), onClick = { selectedIds = emptySet() }, enabled = busyId.isBlank()) { Text("Cancelar", fontSize = 10.sp, maxLines = 1) }
                                        TextButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                selectedIds = if (selectedIds.size == notifications.size) emptySet() else notifications.mapTo(mutableSetOf()) { it.id }
                                            },
                                            enabled = busyId.isBlank(),
                                        ) { Text(if (selectedIds.size == notifications.size) "Quitar selección" else "Seleccionar todo", fontSize = 10.sp, maxLines = 1) }
                                        TextButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = { deleteEverything = false; confirmDelete = true },
                                            enabled = busyId.isBlank(),
                                        ) { Text("Eliminar ${selectedIds.size}", color = colors.accent, fontSize = 10.sp, maxLines = 1) }
                                    } else {
                                        TextButton(modifier = Modifier.weight(1f), onClick = ::markAllRead, enabled = busyId.isBlank()) {
                                            if (busyId == "mark-all") androidx.compose.material3.CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                            else Text("Marcar leídas", fontSize = 10.sp, maxLines = 1)
                                        }
                                        TextButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = { selectedIds = notifications.mapTo(mutableSetOf()) { it.id } },
                                            enabled = busyId.isBlank(),
                                        ) { Text("Seleccionar", fontSize = 10.sp, maxLines = 1) }
                                        TextButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = { deleteEverything = true; confirmDelete = true },
                                            enabled = busyId.isBlank(),
                                        ) { Text("Eliminar todo", color = colors.accent, fontSize = 10.sp, maxLines = 1) }
                                    }
                                }
                                notifications.forEach { item ->
                                    val unread = item.readAt == null
                                    val selected = item.id in selectedIds
                                    ClubCascadeItem {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                                enabled = busyId.isBlank(),
                                                onClick = {
                                                    if (selectedIds.isNotEmpty()) {
                                                        selectedIds = if (selected) selectedIds - item.id else selectedIds + item.id
                                                    } else markRead(item)
                                                },
                                                onLongClick = {
                                                    selectedIds = if (selected) selectedIds - item.id else selectedIds + item.id
                                                },
                                            ),
                                            shape = RoundedCornerShape(15.dp),
                                            color = clubGlassContainerColor(colors.glassSurface),
                                            border = clubGlassContainerBorder(androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                if (selected) colors.accent.copy(alpha = 0.78f)
                                                else if (unread) colors.accent.copy(alpha = 0.48f)
                                                else colors.glassBorder,
                                            )),
                                        ) {
                                            Row(
                                                Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(item.title, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                                    Text(item.body, color = colors.muted, fontSize = 12.sp, lineHeight = 17.sp)
                                                    Text(formatNotificationDate(item.createdAt), color = colors.muted, fontSize = 10.sp)
                                                }
                                                if (selectedIds.isNotEmpty()) {
                                                    if (selected) {
                                                        Icon(
                                                            Icons.Default.CheckCircle,
                                                            contentDescription = "Seleccionado",
                                                            tint = colors.accent,
                                                            modifier = Modifier.padding(horizontal = 8.dp),
                                                        )
                                                    } else {
                                                        Box(
                                                            Modifier
                                                                .padding(horizontal = 8.dp)
                                                                .size(20.dp)
                                                                .border(1.5.dp, colors.muted, CircleShape),
                                                        )
                                                    }
                                                } else {
                                                    if (unread) IconButton(enabled = busyId.isBlank(), onClick = { markRead(item) }) {
                                                        if (busyId == "read:${item.id}") androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                                        else Icon(Icons.Default.MarkEmailRead, contentDescription = "Marcar como leído", tint = colors.accent)
                                                    }
                                                    IconButton(enabled = busyId.isBlank(), onClick = { deleteOne(item) }) {
                                                        if (busyId == "delete:${item.id}") androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                                        else Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar aviso", tint = colors.muted)
                                                    }
                                                }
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
    }

    if (confirmDelete) LiquidGlassAlertDialog(
        onDismissRequest = { if (busyId.isBlank()) confirmDelete = false },
        title = { Text(if (deleteEverything) "Eliminar todas" else "Eliminar avisos seleccionados") },
        text = {
            Text(
                if (deleteEverything) "Se eliminarán todos los avisos de tu cuenta y no se podrán recuperar."
                else "Se eliminarán ${selectedIds.size} avisos y no se podrán recuperar.",
            )
        },
        confirmButton = {
            TextButton(enabled = busyId.isBlank(), onClick = ::deleteConfirmed) {
                if (busyId == "delete") androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Eliminar")
            }
        },
        dismissButton = { TextButton(enabled = busyId.isBlank(), onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}

private fun formatNotificationDate(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale("es", "BO"))
        .withZone(ZoneId.of("America/La_Paz"))
        .format(Instant.parse(value))
}.getOrDefault(value)
