package com.legendclub.barberia.feature.barber

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.History
import com.legendclub.barberia.ui.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.legendclub.barberia.BuildConfig
import com.legendclub.barberia.data.RoleRepository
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
    var barberId by rememberSaveable(userId) { mutableStateOf("") }
    var profile by remember { mutableStateOf<BarberPublicProfile?>(null) }
    var gallery by remember { mutableStateOf<List<BarberGalleryPost>>(emptyList()) }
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
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    var messageSuccess by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable { mutableStateOf(0) }

    val profilePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) profilePhoto = uri.toString()
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
        galleryImages = uris.take(3)
    }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        message = ""
        try {
            check(userId.isNotBlank()) { "Inicia sesión para consultar tu perfil de peluquero." }
            val barber = RoleRepository.activeBarber() ?: error("No se encontró tu perfil de peluquero.")
            barberId = barber.id
            val supabase = SupabaseClientProvider.client
            profile = supabase.from("barber_profiles").select(columns = Columns.list("id", "display_name", "bio", "specialties", "photo_path")) {
                filter { eq("id", barber.id) }
                limit(1)
            }.decodeList<BarberPublicProfile>().firstOrNull() ?: error("No se encontraron los datos del perfil.")
            gallery = supabase.from("gallery_posts").select(columns = Columns.list("id", "title", "status", "source_type", "created_at")) {
                filter { eq("barber_id", barber.id) }
                order("created_at", Order.DESCENDING)
                limit(30)
            }.decodeList<BarberGalleryPost>()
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

    fun chooseProfilePhoto() = profilePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun chooseGalleryImages() = galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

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
                refreshKey++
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
                refreshKey++
            } catch (reason: Exception) {
                if (uploaded.isNotEmpty()) runCatching { SupabaseClientProvider.client.storage.from("public-media").delete(*uploaded.toTypedArray()) }
                message = reason.message ?: "No se pudo publicar."
                messageSuccess = false
            } finally {
                busy = false
            }
        }
    }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item {
                    PageHeading(
                        if (isGalleryView) "PORTAFOLIO" else "PRESENCIA PÚBLICA",
                        if (isGalleryView) "Mis trabajos" else "Mi perfil público",
                        if (isGalleryView) "Comparte trabajos autorizados o referencias con su fuente." else "Actualiza la información que tus clientes ven al reservar.",
                    )
                }
                if (loading) item { InlineNotice("Cargando tu perfil…", success = true) }
                if (message.isNotBlank()) item { InlineNotice(message, success = messageSuccess) }
                if (!isGalleryView && profile != null) item {
                    GlassCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val image = profilePhoto?.let(Uri::parse)?.toString()?.takeIf(String::isNotBlank) ?: profile?.photoPath?.let(::barberMediaUrl)
                            if (image != null) AsyncImage(model = image, contentDescription = "Foto de perfil", modifier = Modifier.size(74.dp).clip(RoundedCornerShape(19.dp)), contentScale = ContentScale.Crop)
                            else Surface(modifier = Modifier.size(74.dp), shape = RoundedCornerShape(19.dp), color = colors.glassRaised) {
                                Icon(Icons.Default.Person, null, modifier = Modifier.padding(22.dp), tint = colors.accent)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(profile?.displayName.orEmpty(), color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(profile?.bio?.takeIf(String::isNotBlank) ?: "Agrega una presentación para que los clientes te conozcan.", color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
                                Text(profile?.specialties.orEmpty().joinToString(" · ").ifBlank { "Especialidades por definir" }, color = colors.muted, fontSize = 10.sp)
                            }
                        }
                        if (profilePhoto != null) AsyncImage(model = profilePhoto, contentDescription = "Nueva foto de perfil", modifier = Modifier.size(110.dp).clip(RoundedCornerShape(16.dp)).align(Alignment.CenterHorizontally), contentScale = ContentScale.Crop)
                        ClubButton(if (profilePhoto != null) "Cambiar fotografía seleccionada" else "Elegir fotografía", secondary = true, onClick = ::chooseProfilePhoto)
                        ClubTextField("Nombre público", displayName, { displayName = it.take(80) }, placeholder = "Tu nombre profesional")
                        ClubTextField("Especialidades separadas por coma", specialties, { specialties = it.take(160) }, placeholder = "Degradados, barba, diseño")
                        ClubTextField("Presentación", bio, { bio = it.take(500) }, placeholder = "Cuéntales sobre tu experiencia", singleLine = false)
                        ClubButton("Guardar perfil", loading = busy, enabled = !loading, onClick = ::saveProfile)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Apariencia", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Elige el tema de la app o usa el de tu teléfono.", color = colors.muted, fontSize = 11.sp)
                            AppearanceSelector(appearance, onAppearanceChange)
                        }
                    }
                }
                if (isGalleryView) {
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Default.Image, null, tint = colors.accent)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Nueva publicación", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text("Se publicará en la galería del equipo.", color = colors.muted, fontSize = 11.sp)
                                }
                            }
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
                            ClubButton(if (galleryImages.isNotEmpty()) "Cambiar imágenes (${galleryImages.size})" else "Elegir imágenes · máximo 3", secondary = true, onClick = ::chooseGalleryImages)
                            ClubButton("Publicar en la galería", loading = busy, onClick = ::publishGallery)
                        }
                    }
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Default.History, null, tint = colors.accent)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Publicaciones recientes", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text("El estado se sincroniza con la galería pública.", color = colors.muted, fontSize = 11.sp)
                                }
                            }
                            if (gallery.isEmpty()) Text("Aún no publicaste imágenes. Tu primera publicación aparecerá cuando la compartas.", color = colors.muted, fontSize = 12.sp)
                            gallery.forEach { post ->
                                Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(post.title, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("${if (post.sourceType == "reference") "Referencia" else "Trabajo propio"} · ${post.status} · ${post.createdAt.take(10)}", color = colors.muted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
                if (message.isNotBlank() && !messageSuccess) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
            }
            BarberNavigationBar(active = if (isGalleryView) "trabajos" else "perfil", onNavigate = { key ->
                onNavigate(when (key) { "agenda" -> "barber-home"; "perfil" -> "barber-profile"; "trabajos" -> "barber-works"; else -> "barber-balance" })
            })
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
        color = if (selected) colors.accentSoft else colors.glassRaised,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) colors.accent else colors.glassBorder),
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
