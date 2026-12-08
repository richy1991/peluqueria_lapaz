package com.legendclub.barberia.feature.client

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.Badge
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MailOutline
import com.legendclub.barberia.ui.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import com.legendclub.barberia.ui.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseTableChangeListener
import com.legendclub.barberia.ui.components.ClientNavigationBar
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

@Serializable
private data class ClientProfile(
    @SerialName("full_name") val fullName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val status: String = "active",
    @SerialName("no_show_count") val noShowCount: Int = 0,
    @SerialName("is_blacklisted") val isBlacklisted: Boolean = false,
    @SerialName("is_blocked") val isBlocked: Boolean = false,
)

@Composable
fun ClientProfileScreen(
    appearance: String,
    onAppearanceChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val user = supabase.auth.currentSessionOrNull()?.user
    val userId = user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-profile", userId) }
    var profile by remember(userId) { mutableStateOf(ScreenSnapshotCache.peek(snapshotKey, ClientProfile.serializer())) }
    var loading by rememberSaveable(userId) { mutableStateOf(profile == null) }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var signOutBusy by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (profile == null) profile = ScreenSnapshotCache.read(context, snapshotKey, ClientProfile.serializer())
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = profile == null
        try {
            if (userId.isBlank()) throw IllegalStateException("Inicia sesión para consultar tu perfil.")
            val fresh = supabase.from("profiles").select(columns = Columns.list(
                "full_name", "email", "phone", "avatar_url", "status", "no_show_count", "is_blacklisted", "is_blocked",
            )) {
                filter { eq("id", userId) }
            }.decodeList<ClientProfile>().single()
            profile = fresh
            runCatching { ScreenSnapshotCache.write(context, snapshotKey, fresh, ClientProfile.serializer()) }
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar tu perfil."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    if (userId.isNotBlank()) {
        SupabaseTableChangeListener(
            channelName = "client-profile-$userId",
            tables = setOf("profiles"),
            onChanged = { ScreenSnapshotCache.invalidate(snapshotKey) },
        )
    }

    val displayName = profile?.fullName?.takeIf(String::isNotBlank)
        ?: user?.email?.substringBefore('@')?.takeIf(String::isNotBlank)
        ?: "Cliente"
    val initials = displayName.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase().ifBlank { "LC" }

    fun signOut() {
        signOutBusy = true
        error = ""
        scope.launch {
            try {
                supabase.auth.signOut()
            } catch (reason: Exception) {
                error = reason.message ?: "No se pudo cerrar sesión."
            } finally {
                signOutBusy = false
                showSignOutDialog = false
            }
        }
    }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item { PageHeading("CUENTA PERSONAL", "Mi perfil", "Consulta los datos asociados a tu cuenta LEGEND CLUB.") }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading) item { InlineNotice("Cargando tu perfil…", success = true) }
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (!profile?.avatarUrl.isNullOrBlank()) {
                            androidx.compose.material3.Surface(
                                modifier = Modifier.size(96.dp),
                                shape = CircleShape,
                                color = colors.glassRaised,
                                border = BorderStroke(1.dp, colors.glassBorder),
                                shadowElevation = 0.dp,
                            ) {
                                AsyncImage(
                                    model = profile?.avatarUrl,
                                    contentDescription = "Foto de $displayName",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            }
                        } else {
                            androidx.compose.material3.Surface(
                                modifier = Modifier.size(96.dp),
                                shape = CircleShape,
                                color = colors.glassRaised,
                                border = BorderStroke(1.dp, colors.glassBorder),
                                shadowElevation = 0.dp,
                            ) {
                                Text(initials, color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 27.dp))
                            }
                        }
                        androidx.compose.material3.Surface(shape = CircleShape, color = colors.accentSoft, border = BorderStroke(1.dp, colors.glassBorder)) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Badge, null, tint = colors.accent, modifier = Modifier.size(14.dp))
                                Text("Cliente", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(displayName, color = colors.text, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (profile != null) item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Tu cuenta", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text("Datos de tu perfil", color = colors.muted, fontSize = 12.sp)
                            }
                            IconButton(onClick = { onNavigate("client-edit-profile") }) { Icon(Icons.Default.Edit, "Editar perfil", tint = colors.accent) }
                            IconButton(onClick = { onNavigate("client-notifications") }) { Icon(Icons.Default.Notifications, "Ver notificaciones", tint = colors.accent) }
                            IconButton(onClick = { onNavigate("client-notification-settings") }) { Icon(Icons.Default.Settings, "Configurar notificaciones", tint = colors.accent) }
                        }
                        ProfileInfoRow(Icons.Default.MailOutline, "Correo", profile?.email ?: user?.email ?: "Pendiente")
                        ProfileInfoRow(Icons.Default.Phone, "Teléfono", profile?.phone ?: "Pendiente de registrar")
                        ProfileInfoRow(
                            Icons.Default.CheckCircle,
                            "Estado",
                            if (profile?.status == "active") "Activo" else profile?.status ?: "Pendiente",
                            valueColor = if (profile?.status == "active") colors.success else colors.text,
                        )
                        ProfileInfoRow(Icons.Default.WarningAmber, "Inasistencias", (profile?.noShowCount ?: 0).toString())
                        if (profile?.isBlacklisted == true) InlineNotice("Tu cuenta tiene una alerta por inasistencias.", success = true)
                        if (profile?.isBlocked == true) InlineNotice("Las nuevas reservas están bloqueadas. Contacta al negocio.")
                    }
                }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.NotificationsActive, null, tint = colors.accent)
                            Column {
                                Text("Preferencias y ayuda", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Personaliza la apariencia y consulta tu cuenta.", color = colors.muted, fontSize = 11.sp)
                            }
                        }
                        // La selección persistente de tema se conecta al almacén nativo al terminar el bloque de apariencia.
                        Text("Apariencia", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        AppearancePreferenceControl(appearance, onAppearanceChange)
                        ClubButton("Historial", secondary = true, onClick = { onNavigate("client-history") })
                        ClubButton("Cerrar sesión", secondary = true, enabled = !signOutBusy, loading = signOutBusy, onClick = { showSignOutDialog = true })
                    }
                }
                if (error.isNotBlank()) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
            }
            ClientNavigationBar(active = "perfil", onNavigate = { key ->
                val route = when (key) {
                    "inicio" -> "client-home"
                    "productos" -> "client-products"
                    "puntos" -> "client-points"
                    else -> "client-profile"
                }
                if (key != "perfil") onNavigate(route)
            })
        }
    }

    if (showSignOutDialog) AlertDialog(
        onDismissRequest = { if (!signOutBusy) showSignOutDialog = false },
        title = { Text("Cerrar sesión") },
        text = { Text("¿Quieres salir de tu cuenta en este dispositivo?") },
        confirmButton = { TextButton(enabled = !signOutBusy, onClick = ::signOut) { Text("Cerrar sesión") } },
        dismissButton = { TextButton(enabled = !signOutBusy, onClick = { showSignOutDialog = false }) { Text("Seguir aquí") } },
    )
}

@Composable
private fun ProfileInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = LocalClubColors.current.text) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(17.dp))
        Text(label, modifier = Modifier.size(width = 84.dp, height = 19.dp), color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(value, modifier = Modifier.weight(1f), color = valueColor, fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AppearancePreferenceControl(appearance: String, onAppearanceChange: (String) -> Unit) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro").forEach { (value, label) ->
            Surface(
                onClick = { onAppearanceChange(value) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                color = if (appearance == value) colors.accentSoft else colors.glassRaised,
                border = BorderStroke(1.dp, if (appearance == value) colors.accent else colors.glassBorder),
            ) { Text(label, Modifier.padding(vertical = 12.dp).fillMaxWidth(), color = if (appearance == value) colors.accent else colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        }
    }
}
