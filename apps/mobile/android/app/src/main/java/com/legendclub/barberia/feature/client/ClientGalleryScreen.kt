package com.legendclub.barberia.feature.client

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.ContentCut
import com.legendclub.barberia.ui.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseTableChangeListener
import com.legendclub.barberia.ui.components.AppBackButton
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
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Serializable
private data class GalleryBarber(val displayName: String? = null)

@Serializable
private data class GalleryPost(
    val id: String,
    val title: String,
    val description: String? = null,
    @SerialName("image_path") val imagePath: String,
    @SerialName("image_paths") val imagePaths: List<String> = emptyList(),
    @SerialName("source_type") val sourceType: String,
    @SerialName("source_url") val sourceUrl: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("barber_profiles") val barberProfile: GalleryBarber? = null,
)

@Serializable
private data class GallerySnapshot(val posts: List<GalleryPost>)

@Composable
fun ClientGalleryScreen(onNavigate: (String) -> Unit, onBack: () -> Unit) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val supabase = SupabaseClientProvider.client
    val userId = supabase.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-gallery", userId) }
    val cachedSnapshot = remember(userId) { ScreenSnapshotCache.peek(snapshotKey, GallerySnapshot.serializer()) }
    var posts by remember(userId) { mutableStateOf(cachedSnapshot?.posts.orEmpty()) }
    var loading by rememberSaveable(userId) { mutableStateOf(cachedSnapshot == null) }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (cachedSnapshot == null && posts.isEmpty()) {
            posts = ScreenSnapshotCache.read(context, snapshotKey, GallerySnapshot.serializer())?.posts.orEmpty()
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = posts.isEmpty()
        try {
            check(userId.isNotBlank()) { "Inicia sesión para ver la galería." }
            posts = supabase.from("gallery_posts").select(columns = Columns.list(
                "id", "title", "description", "image_path", "image_paths", "source_type", "source_url", "created_at", "barber_profiles(display_name)",
            )) {
                filter { eq("status", "published") }
                order("featured", Order.DESCENDING)
                order("sort_order", Order.ASCENDING)
                order("created_at", Order.DESCENDING)
                limit(80)
            }.decodeList<GalleryPost>()
            runCatching { ScreenSnapshotCache.write(context, snapshotKey, GallerySnapshot(posts), GallerySnapshot.serializer()) }
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudieron cargar los trabajos del equipo."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    if (userId.isNotBlank()) {
        SupabaseTableChangeListener(
            channelName = "client-gallery-$userId",
            tables = setOf("gallery_posts", "barber_profiles"),
            onChanged = { ScreenSnapshotCache.invalidate(snapshotKey) },
        )
    }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item { AppBackButton(onBack) }
                item { PageHeading("PORTAFOLIO DEL EQUIPO", "Trabajos Legend", "Estilos publicados por los peluqueros de LEGEND CLUB.") }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading && posts.isEmpty()) item { InlineNotice("Cargando trabajos del equipo…", success = true) }
                posts.forEachIndexed { index, post ->
                    item(key = post.id) {
                        GlassCard(enteringDelayMillis = (80 + index * 45).coerceAtMost(350)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Image, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(post.title, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${post.barberProfile?.displayName ?: "Equipo LEGEND"} · ${if (post.sourceType == "reference") "Referencia" else "Trabajo propio"}",
                                        color = colors.muted,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                            val paths = post.imagePaths.ifEmpty { listOf(post.imagePath) }.take(3)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                paths.forEach { path ->
                                    AsyncImage(
                                        model = galleryMediaUrl(path),
                                        contentDescription = "${post.title}, foto",
                                        modifier = Modifier.weight(1f).height(170.dp).clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                            if (!post.description.isNullOrBlank()) Text(post.description, color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp)
                            if (post.sourceType == "reference" && !post.sourceUrl.isNullOrBlank()) {
                                ClubButton("Ver fuente", secondary = true, onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(post.sourceUrl))) }
                                })
                            }
                        }
                    }
                }
                if (!loading && posts.isEmpty() && error.isBlank()) item {
                    GlassCard {
                        Icon(Icons.Default.ContentCut, null, tint = colors.accent, modifier = Modifier.size(28.dp))
                        Text("La galería está vacía", color = colors.text, fontWeight = FontWeight.Bold)
                        Text("Cuando el equipo publique nuevos trabajos, se mostrarán aquí.", color = colors.muted, fontSize = 12.sp)
                    }
                }
                if (error.isNotBlank()) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
                item { Spacer(Modifier.height(2.dp)) }
            }
            ClientNavigationBar(active = "inicio", onNavigate = { key ->
                onNavigate(when (key) {
                    "inicio" -> "client-home"
                    "productos" -> "client-products"
                    "puntos" -> "client-points"
                    else -> "client-profile"
                })
            })
        }
    }
}

private fun galleryMediaUrl(path: String): String {
    if (path.startsWith("https://") || path.startsWith("http://")) return path
    val encoded = path.split('/').joinToString("/") { URLEncoder.encode(it, StandardCharsets.UTF_8.name()).replace("+", "%20") }
    return "${BuildConfig.SUPABASE_URL.trimEnd('/')}/storage/v1/object/public/public-media/$encoded"
}
