package com.legendclub.barberia.feature.barber

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import com.legendclub.barberia.ui.icons.filled.History
import com.legendclub.barberia.ui.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import com.legendclub.barberia.ui.icons.filled.Badge
import com.legendclub.barberia.ui.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import com.legendclub.barberia.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.legendclub.barberia.BuildConfig
import com.legendclub.barberia.data.RoleRepository
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.PushTokenRepository
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.BarberNavigationBar
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTextField
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID

@Serializable
private data class BarberPublicProfile(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val bio: String? = null,
    val specialties: List<String>? = null,
    @SerialName("photo_path") val photoPath: String? = null,
)

@Serializable
private data class BarberGalleryPost(
    val id: String,
    val title: String,
    val status: String,
    @SerialName("source_type") val sourceType: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("image_path") val imagePath: String? = null,
    @SerialName("image_paths") val imagePaths: List<String> = emptyList(),
)

@Serializable
private data class BarberAccountProfile(
    val email: String? = null,
    val phone: String? = null,
    val status: String = "active",
    @SerialName("no_show_count") val noShowCount: Int = 0,
)

@Serializable
private data class BarberManagerSnapshot(
    val barberId: String,
    val profile: BarberPublicProfile,
    val accountProfile: BarberAccountProfile? = null,
    val gallery: List<BarberGalleryPost> = emptyList(),
)

@Serializable
private data class UpdateBarberProfileRequest(
    @SerialName("public_name") val publicName: String,
    @SerialName("biography") val biography: String,
    @SerialName("barber_specialties") val specialties: List<String>,
    @SerialName("profile_photo_path") val photoPath: String?,
)

@Serializable
private data class PublishBarberGalleryRequest(
    @SerialName("post_title") val title: String,
    @SerialName("post_description") val description: String,
    @SerialName("post_image_paths") val imagePaths: List<String>,
    @SerialName("post_source_type") val sourceType: String,
    @SerialName("post_source_url") val sourceUrl: String?,
    @SerialName("has_client_consent") val hasClientConsent: Boolean,
)

@Composable
fun BarberProfileManagerScreen(
    view: String,
    appearance: String,
    onAppearanceChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val isGalleryView = view == "gallery"
    val snapshotKey = remember(userId, isGalleryView) {
        ScreenSnapshotCache.key(if (isGalleryView) "barber-gallery" else "barber-profile", userId)
    }
    var snapshot by remember(userId, isGalleryView) {
        mutableStateOf(ScreenSnapshotCache.peek(snapshotKey, BarberManagerSnapshot.serializer()))
    }
    var barberId by rememberSaveable(userId, isGalleryView) { mutableStateOf(snapshot?.barberId.orEmpty()) }
    var profile by remember(userId, isGalleryView) { mutableStateOf(snapshot?.profile) }
    var accountProfile by remember(userId, isGalleryView) { mutableStateOf(snapshot?.accountProfile) }
    var gallery by remember(userId, isGalleryView) { mutableStateOf(snapshot?.gallery.orEmpty()) }
    var displayName by rememberSaveable(userId) { mutableStateOf("") }
    var bio by rememberSaveable(userId) { mutableStateOf("") }
    var specialties by rememberSaveable(userId) { mutableStateOf("") }
    var profilePhoto by rememberSaveable(userId) { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var sourceType by rememberSaveable { mutableStateOf("own_work") }
    var sourceUrl by rememberSaveable { mutableStateOf("") }
    var clientConsent by rememberSaveable { mutableStateOf(false) }
    var galleryImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var loading by rememberSaveable(userId, isGalleryView) { mutableStateOf(snapshot == null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var editProfileOpen by rememberSaveable { mutableStateOf(false) }
    var publishWorkOpen by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    var messageSuccess by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var signOutBusy by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }

    val profilePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) profilePhoto = uri.toString()
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
        galleryImages = uris.take(3)
    }

    LaunchedEffect(snapshotKey, refreshKey) {
        message = ""
        if (snapshot == null) {
            ScreenSnapshotCache.read(context, snapshotKey, BarberManagerSnapshot.serializer())?.let { cached ->
                snapshot = cached
                barberId = cached.barberId
                profile = cached.profile
                accountProfile = cached.accountProfile
                gallery = cached.gallery
                displayName = cached.profile.displayName
                bio = cached.profile.bio.orEmpty()
                specialties = cached.profile.specialties.orEmpty().joinToString(", ")
            }
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey)) {
            loading = false
            return@LaunchedEffect
        }
        loading = snapshot == null
        try {
            check(userId.isNotBlank()) { "Inicia sesión para consultar tu perfil de peluquero." }
            val barber = RoleRepository.activeBarber() ?: error("No se encontró tu perfil de peluquero.")
            barberId = barber.id
            val supabase = SupabaseClientProvider.client
            accountProfile = runCatching {
                supabase.from("profiles").select(columns = Columns.list("email", "phone", "status", "no_show_count")) {
                    filter { eq("id", userId) }
                    limit(1)
                }.decodeList<BarberAccountProfile>().firstOrNull()
            }.getOrNull()
            profile = supabase.from("barber_profiles").select(columns = Columns.list("id", "display_name", "bio", "specialties", "photo_path")) {
                filter { eq("id", barber.id) }
                limit(1)
            }.decodeList<BarberPublicProfile>().firstOrNull() ?: error("No se encontraron los datos del perfil.")
            gallery = supabase.from("gallery_posts").select(columns = Columns.list("id", "title", "status", "source_type", "created_at", "image_path", "image_paths")) {
                filter { eq("barber_id", barber.id); eq("created_by", userId) }
                order("created_at", Order.DESCENDING)
                limit(30)
            }.decodeList<BarberGalleryPost>()
            val freshSnapshot = BarberManagerSnapshot(
                barberId = barber.id,
                profile = profile ?: error("No se encontraron los datos del perfil."),
                accountProfile = accountProfile,
                gallery = gallery,
            )
            snapshot = freshSnapshot
            ScreenSnapshotCache.write(context, snapshotKey, freshSnapshot, BarberManagerSnapshot.serializer())
            ScreenSnapshotCache.markRefreshed(snapshotKey)
            profile?.let { current ->
                displayName = current.displayName
                bio = current.bio.orEmpty()
                specialties = current.specialties.orEmpty().joinToString(", ")
            }
        } catch (reason: Exception) {
            message = reason.message ?: "No se pudieron cargar los datos."
            messageSuccess = false
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    fun chooseProfilePhoto() = profilePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun chooseGalleryImages() = galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    fun forceRefresh() {
        ScreenSnapshotCache.invalidate(snapshotKey)
        refreshKey++
    }

    fun signOut() {
        signOutBusy = true
        scope.launch {
            try {
                PushTokenRepository.signOut(context)
            } catch (reason: Exception) {
                message = reason.message ?: "No se pudo cerrar sesiÃ³n."
                messageSuccess = false
            } finally {
                signOutBusy = false
                showSignOutDialog = false
            }
        }
    }

    fun saveProfile() {
        val name = displayName.trim()
        if (name.length !in 2..80) {
            message = "El nombre público debe tener entre 2 y 80 caracteres."
            messageSuccess = false
            return
        }
        busy = true
        message = ""
        scope.launch {
            var uploadedPath: String? = null
            try {
                if (!profilePhoto.isNullOrBlank()) uploadedPath = uploadBarberImage(context, Uri.parse(profilePhoto), userId, "profile")
                SupabaseClientProvider.client.postgrest.rpc(
                    "update_my_barber_profile",
                    UpdateBarberProfileRequest(
                        publicName = name,
                        biography = bio.trim(),
                        specialties = specialties.split(',').map(String::trim).filter(String::isNotBlank),
                        photoPath = uploadedPath,
                    ),
                )
                profilePhoto = null
                message = "Tu perfil público se actualizó correctamente."
                messageSuccess = true
                editProfileOpen = false
                forceRefresh()
            } catch (reason: Exception) {
                if (!uploadedPath.isNullOrBlank()) runCatching { SupabaseClientProvider.client.storage.from("public-media").delete(uploadedPath) }
                message = reason.message ?: "No se pudo guardar el perfil."
                messageSuccess = false
            } finally {
                busy = false
            }
        }
    }

    fun publishGallery() {
        val cleanTitle = title.trim()
        val cleanUrl = sourceUrl.trim()
        when {
            cleanTitle.length !in 2..120 -> { message = "El título debe tener entre 2 y 120 caracteres."; messageSuccess = false; return }
            galleryImages.isEmpty() -> { message = "Selecciona al menos una imagen."; messageSuccess = false; return }
            sourceType == "own_work" && !clientConsent -> { message = "Confirma que tienes autorización del cliente."; messageSuccess = false; return }
            sourceType == "reference" && !cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true) -> { message = "Una referencia debe incluir un enlace web válido."; messageSuccess = false; return }
        }
        busy = true
        message = ""
        scope.launch {
            val uploaded = mutableListOf<String>()
            try {
                galleryImages.forEach { uri -> uploaded += uploadBarberImage(context, uri, userId, "gallery") }
                SupabaseClientProvider.client.postgrest.rpc(
                    "barber_publish_gallery_v2",
                    PublishBarberGalleryRequest(
                        title = cleanTitle,
                        description = description.trim(),
                        imagePaths = uploaded,
                        sourceType = sourceType,
                        sourceUrl = if (sourceType == "reference") cleanUrl else null,
                        hasClientConsent = sourceType == "own_work" && clientConsent,
                    ),
                )
                title = ""
                description = ""
                sourceUrl = ""
                clientConsent = false
                galleryImages = emptyList()
                message = "La publicación se compartió con la galería de la app."
                messageSuccess = true
                publishWorkOpen = false
                forceRefresh()
            } catch (reason: Exception) {
                if (uploaded.isNotEmpty()) runCatching { SupabaseClientProvider.client.storage.from("public-media").delete(*uploaded.toTypedArray()) }
                message = reason.message ?: "No se pudo publicar."
                messageSuccess = false
            } finally {
                busy = false
            }
        }
    }

    val barberName = profile?.displayName?.takeIf(String::isNotBlank)
        ?: SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.email?.substringBefore('@')
        ?: "Peluquero"
    val accountEmail = accountProfile?.email
        ?: SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.email
        ?: "Pendiente"
    val initials = barberName.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase().ifBlank { "LC" }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item {
                    PageHeading(
                        if (isGalleryView) "PORTAFOLIO" else "CUENTA PERSONAL",
                        if (isGalleryView) "Mis trabajos" else "Mi perfil",
                        if (isGalleryView) "Tus publicaciones y sus imágenes." else "Consulta tus datos y tu presentación profesional.",
                    )
                }
                if (loading) item { InlineNotice("Cargando tu perfil...", success = true) }
                if (message.isNotBlank()) item {
                    InlineNotice(
                        message,
                        success = messageSuccess,
                        glass = messageSuccess,
                        dismissAfterMillis = if (messageSuccess) 2_000 else 5_000,
                        onDismiss = { message = "" },
                    )
                }

                if (!isGalleryView && profile != null) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            val avatar = profile?.photoPath?.let(::barberMediaUrl)
                            Surface(
                                modifier = Modifier.size(96.dp),
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, colors.border),
                                shadowElevation = 0.dp,
                            ) {
                                if (avatar != null) {
                                    AsyncImage(model = avatar, contentDescription = "Foto de $barberName", modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                                } else {
                                    Text(initials, color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 27.dp))
                                }
                            }
                            Surface(shape = CircleShape, color = colors.accentSoft, border = BorderStroke(1.dp, colors.glassBorder)) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Badge, null, tint = colors.accent, modifier = Modifier.size(14.dp))
                                    Text("Peluquero", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(barberName, color = colors.text, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Tu cuenta", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text("Datos de tu perfil", color = colors.muted, fontSize = 12.sp)
                                }
                                ProfileActionButton(
                                    icon = Icons.Default.Edit,
                                    description = "Editar perfil profesional",
                                    enabled = !loading,
                                    onClick = { editProfileOpen = true },
                                )
                                ProfileActionButton(
                                    icon = Icons.Default.Notifications,
                                    description = "Ver notificaciones",
                                    onClick = { onNavigate("barber-notifications") },
                                )
                                ProfileActionButton(
                                    icon = Icons.Default.Settings,
                                    description = "Configurar notificaciones",
                                    onClick = { onNavigate("barber-notification-settings") },
                                )
                            }
                            BarberProfileInfoRow(Icons.Default.MailOutline, "Correo", accountEmail)
                            BarberProfileInfoRow(Icons.Default.Phone, "Teléfono", accountProfile?.phone ?: "Pendiente de registrar")
                            BarberProfileInfoRow(
                                Icons.Default.CheckCircle,
                                "Estado",
                                if (accountProfile?.status == "active") "Activo" else accountProfile?.status ?: "Pendiente",
                                valueColor = if (accountProfile?.status == "active") colors.success else colors.text,
                            )
                            BarberProfileInfoRow(Icons.Default.WarningAmber, "Inasistencias", accountProfile?.noShowCount?.toString() ?: "0")
                            Text("Perfil profesional", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(profile?.specialties.orEmpty().joinToString(" · ").ifBlank { "Especialidades por definir" }, color = colors.muted, fontSize = 12.sp)
                            Text(profile?.bio?.takeIf(String::isNotBlank) ?: "Agrega una presentación para que los clientes te conozcan.", color = colors.muted, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                    }
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Default.Person, null, tint = colors.accent)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Preferencias y ayuda", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text("Personaliza la apariencia de la app.", color = colors.muted, fontSize = 11.sp)
                                }
                            }
                            Text("Apariencia", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            AppearanceSelector(appearance, onAppearanceChange)
                            ClubButton("Cerrar sesión", secondary = true, enabled = !signOutBusy, loading = signOutBusy, onClick = { showSignOutDialog = true })
                        }
                    }
                }

                if (isGalleryView) {
                    item {
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Catálogo de trabajos", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text("Solo se muestran publicaciones tuyas.", color = colors.text, fontSize = 11.sp)
                                }
                                Surface(
                                    onClick = { message = ""; publishWorkOpen = true },
                                    enabled = !loading && !busy,
                                    shape = RoundedCornerShape(13.dp),
                                    color = colors.accent,
                                    border = BorderStroke(1.dp, colors.accent),
                                ) {
                                    Text(
                                        "Agregar nuevo",
                                        modifier = Modifier.heightIn(min = 46.dp).padding(horizontal = 13.dp, vertical = 12.dp),
                                        color = colors.accentForeground,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    if (gallery.isEmpty() && !loading) item {
                        GlassCard {
                            Text("Todavía no subiste trabajos. Usa Agregar nuevo para crear tu catálogo.", color = colors.text, fontSize = 12.sp)
                        }
                    }
                    items(gallery.chunked(2), key = { row -> row.joinToString("-") { it.id } }) { posts ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            posts.forEach { post -> BarberWorkCatalogCard(post, Modifier.weight(1f)) }
                            if (posts.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                if (message.isNotBlank() && !messageSuccess && !publishWorkOpen && !editProfileOpen) {
                    item { ClubButton("Reintentar", secondary = true, onClick = ::forceRefresh) }
                }
            }
            BarberNavigationBar(active = if (isGalleryView) "trabajos" else "perfil", onNavigate = { key ->
                onNavigate(when (key) { "agenda" -> "barber-home"; "perfil" -> "barber-profile"; "trabajos" -> "barber-works"; else -> "barber-balance" })
            })
        }
    }

    if (editProfileOpen) LiquidGlassAlertDialog(
        onDismissRequest = { if (!busy) editProfileOpen = false },
        title = { Text("Editar perfil") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (profilePhoto != null) AsyncImage(model = profilePhoto, contentDescription = "Nueva foto de perfil", modifier = Modifier.size(100.dp).clip(RoundedCornerShape(16.dp)).align(Alignment.CenterHorizontally), contentScale = ContentScale.Crop)
                if (message.isNotBlank() && !messageSuccess) InlineNotice(message)
                ClubButton(if (profilePhoto != null) "Cambiar fotografía seleccionada" else "Elegir fotografía", secondary = true, onClick = ::chooseProfilePhoto)
                ClubTextField("Nombre público", displayName, { displayName = it.take(80) }, placeholder = "Tu nombre profesional")
                ClubTextField("Especialidades separadas por coma", specialties, { specialties = it.take(160) }, placeholder = "Degradados, barba, diseño")
                ClubTextField("Presentación", bio, { bio = it.take(500) }, placeholder = "Cuéntales sobre tu experiencia", singleLine = false)
            }
        },
        confirmButton = { TextButton(enabled = !busy && !loading, onClick = ::saveProfile) { Text(if (busy) "Guardando…" else "Guardar perfil") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { editProfileOpen = false }) { Text("Cancelar") } },
        containerColor = clubGlassContainerColor(colors.glassSurface),
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )

    if (publishWorkOpen) LiquidGlassAlertDialog(
        onDismissRequest = { if (!busy) publishWorkOpen = false },
        title = { Text("Publicar trabajo") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (message.isNotBlank() && !messageSuccess) InlineNotice(message)
                Text("Se publicará en la galería del equipo.", color = colors.muted, fontSize = 12.sp)
                ClubTextField("Título", title, { title = it.take(120) }, placeholder = "Ej. Degradado medio")
                ClubTextField("Descripción", description, { description = it.take(500) }, placeholder = "Detalles del corte o estilo", singleLine = false)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Trabajo propio", sourceType == "own_work", Modifier.weight(1f)) { sourceType = "own_work" }
                    ChoiceChip("Referencia", sourceType == "reference", Modifier.weight(1f)) { sourceType = "reference" }
                }
                if (sourceType == "reference") ClubTextField("Enlace de la fuente", sourceUrl, { sourceUrl = it.take(500) }, placeholder = "https://…", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri))
                else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Tengo autorización del cliente", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Necesario para compartir trabajos propios.", color = colors.muted, fontSize = 10.sp)
                    }
                    Switch(checked = clientConsent, onCheckedChange = { clientConsent = it })
                }
                if (galleryImages.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    galleryImages.forEachIndexed { index, uri ->
                        AsyncImage(model = uri, contentDescription = "Imagen seleccionada ${index + 1}", modifier = Modifier.weight(1f).height(90.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                    }
                }
                if (busy) Text("Subiendo las imágenes y guardando el trabajo?", color = colors.muted, fontSize = 11.sp)
                ClubButton(if (galleryImages.isNotEmpty()) "Cambiar imágenes (${galleryImages.size})" else "Elegir imágenes · máximo 3", secondary = true, onClick = ::chooseGalleryImages)
            }
        },
        confirmButton = { TextButton(enabled = !busy && !loading, onClick = ::publishGallery) { Text(if (busy) "Publicando…" else "Compartir trabajo") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { publishWorkOpen = false }) { Text("Cancelar") } },
        containerColor = clubGlassContainerColor(colors.glassSurface),
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )

    if (showSignOutDialog) LiquidGlassAlertDialog(
        onDismissRequest = { if (!signOutBusy) showSignOutDialog = false },
        title = { Text("Cerrar sesión") },
        text = { Text("¿Quieres salir de tu cuenta en este dispositivo?") },
        confirmButton = { TextButton(enabled = !signOutBusy, onClick = ::signOut) { Text("Cerrar sesión") } },
        dismissButton = { TextButton(enabled = !signOutBusy, onClick = { showSignOutDialog = false }) { Text("Seguir aquí") } },
        containerColor = clubGlassContainerColor(colors.glassSurface),
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )
}

@Composable
private fun ProfileActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LocalClubColors.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(42.dp),
        shape = RoundedCornerShape(12.dp),
        color = colors.raised,
        contentColor = colors.accent,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 0.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(19.dp), tint = colors.accent)
        }
    }
}

@Composable
private fun BarberProfileInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = LocalClubColors.current.text,
) {
    val colors = LocalClubColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(17.dp))
        Text(label, modifier = Modifier.width(88.dp), color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(value, modifier = Modifier.weight(1f), color = valueColor, fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BarberWorkCatalogCard(post: BarberGalleryPost, modifier: Modifier = Modifier) {
    val colors = LocalClubColors.current
    val imagePath = post.imagePaths.firstOrNull() ?: post.imagePath
    val imageUrl = imagePath?.let(::barberMediaUrl)
    val status = when (post.status.lowercase()) {
        "published" -> "Publicado"
        "pending" -> "Pendiente"
        "hidden" -> "Oculto"
        else -> post.status
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = clubGlassContainerColor(colors.glassSurface),
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = post.title,
                    modifier = Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(10.dp)).background(Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Image, contentDescription = null, tint = colors.muted, modifier = Modifier.size(30.dp)) }
            }
            Text(post.title, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${if (post.sourceType == "reference") "Referencia" else "Trabajo propio"} · $status",
                color = colors.muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(post.createdAt.take(10), color = colors.muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalClubColors.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentSoft else colors.raised,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) colors.accent else colors.border),
    ) {
        Text(label, modifier = Modifier.padding(vertical = 13.dp, horizontal = 10.dp), color = if (selected) colors.accent else colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AppearanceSelector(appearance: String, onChange: (String) -> Unit) {
    val colors = LocalClubColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro").forEach { (value, label) ->
            ChoiceChip(label, appearance == value, Modifier.weight(1f)) { onChange(value) }
        }
    }
}

private fun barberMediaUrl(path: String): String {
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    val encoded = path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20") }
    return "${BuildConfig.SUPABASE_URL.trimEnd('/')}/storage/v1/object/public/public-media/$encoded"
}

private suspend fun uploadBarberImage(context: Context, uri: Uri, userId: String, folder: String): String {
    val bytes = compressBarberImage(context, uri)
    check(bytes.size <= 8 * 1024 * 1024) { "La imagen supera el límite permitido de 8 MB." }
    val path = "barbers/$userId/$folder/${UUID.randomUUID()}.jpg"
    SupabaseClientProvider.client.storage.from("public-media").upload(path, bytes) { upsert = false }
    return path
}

private fun compressBarberImage(context: Context, uri: Uri): ByteArray {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        ?: error("No se pudo leer la imagen seleccionada.")
    var sample = 1
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("No se pudo procesar la imagen seleccionada.")
    return ByteArrayOutputStream().use { output ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, output)
        bitmap.recycle()
        output.toByteArray()
    }
}
