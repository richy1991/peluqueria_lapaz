package com.legendclub.barberia.feature.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.ui.components.AppBackButton
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTextField
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class EditableProfile(
    @SerialName("full_name") val fullName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    @SerialName("phone_normalized") val phoneNormalized: String? = null,
    @SerialName("phone_confirmed_at") val phoneConfirmedAt: String? = null,
)

@Serializable
private data class EditableProfileUpdate(
    @SerialName("full_name") val fullName: String,
    val phone: String?,
    @SerialName("phone_normalized") val phoneNormalized: String?,
    @SerialName("phone_confirmed_at") val phoneConfirmedAt: String?,
    @SerialName("updated_at") val updatedAt: String,
)

@Composable
fun ClientEditProfileScreen(onBack: () -> Unit) {
    val colors = LocalClubColors.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val user = supabase.auth.currentSessionOrNull()?.user
    val userId = user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-edit-profile", userId) }
    var profile by remember(userId) { mutableStateOf<EditableProfile?>(null) }
    var fullName by rememberSaveable(userId) { mutableStateOf("") }
    var phone by rememberSaveable(userId) { mutableStateOf("") }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var successMessage by rememberSaveable { mutableStateOf("") }
    var saved by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        error = ""
        try {
            if (userId.isBlank()) error = "Inicia sesión para editar tu perfil."
            else {
                val row = supabase.from("profiles").select(columns = Columns.list(
                    "full_name", "email", "phone", "phone_normalized", "phone_confirmed_at",
                )) { filter { eq("id", userId) } }.decodeList<EditableProfile>().firstOrNull()
                    ?: throw IllegalStateException("No se encontraron los datos del perfil.")
                profile = row
                fullName = row.fullName.orEmpty()
                phone = row.phone.orEmpty()
            }
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudieron cargar tus datos. Revisa tu conexión."
        } finally {
            loading = false
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        }
    }

    fun save() {
        if (busy || saved) return
        val name = fullName.trim().replace(Regex("\\s+"), " ")
        val cleanPhone = phone.trim()
        val normalizedPhone = cleanPhone.filter(Char::isDigit)
        if (name.length !in 2..80) {
            error = "Escribe un nombre de entre 2 y 80 caracteres."
            return
        }
        if (cleanPhone.isNotEmpty() && normalizedPhone.length !in 7..15) {
            error = "El teléfono debe tener entre 7 y 15 dígitos, incluido el código de país si corresponde."
            return
        }
        val original = profile ?: return
        busy = true
        error = ""
        successMessage = ""
        scope.launch {
            var shouldReturn = false
            try {
                val currentPhone = original.phoneNormalized ?: original.phone.orEmpty().filter(Char::isDigit)
                supabase.from("profiles").update(
                    EditableProfileUpdate(
                        fullName = name,
                        phone = cleanPhone.ifBlank { null },
                        phoneNormalized = normalizedPhone.ifBlank { null },
                        phoneConfirmedAt = if (normalizedPhone == currentPhone) original.phoneConfirmedAt else null,
                        updatedAt = java.time.Instant.now().toString(),
                    ),
                ) { filter { eq("id", userId) } }
                profile = original.copy(fullName = name, phone = cleanPhone.ifBlank { null }, phoneNormalized = normalizedPhone.ifBlank { null })
                saved = true
                successMessage = "Tus datos se guardaron correctamente."
                shouldReturn = true
            } catch (reason: Exception) {
                error = reason.message ?: "No se pudieron guardar los cambios. Revisa tu conexión."
            } finally {
                busy = false
            }
            if (shouldReturn) {
                delay(2_000)
                onBack()
            }
        }
    }

    ClubBackdrop(floatingPageHeader = true) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { AppBackButton(onBack) }
            item { PageHeading("CUENTA PERSONAL", "Editar perfil", "Actualiza el nombre y el teléfono de contacto de tu cuenta.") }
            if (error.isNotBlank()) item { InlineNotice(error) }
            if (successMessage.isNotBlank()) item { InlineNotice(successMessage, success = true, glass = true, dismissAfterMillis = 2_000, onDismiss = { successMessage = "" }) }
            if (loading) item { InlineNotice("Cargando tus datos…", success = true) }
            profile?.let { row ->
                item {
                    GlassCard {
                        Text("Datos personales", color = colors.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Tu correo se mantiene como dato de acceso.", color = colors.muted, fontSize = 12.sp)
                        ClubTextField(
                            "Nombre completo", fullName, { fullName = it.take(80); error = "" },
                            placeholder = "Tu nombre", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        )
                        ClubTextField(
                            "Número de teléfono", phone, { phone = it.take(24); error = "" },
                            placeholder = "Ej. +591 70000000", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        )
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Correo electrónico", color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(row.email ?: user?.email ?: "No disponible", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        ClubButton(if (saved) "Guardado" else "Guardar cambios", loading = busy, enabled = !loading && !saved, onClick = ::save)
                        ClubButton("Cancelar", secondary = true, enabled = !busy && !saved, onClick = onBack)
                    }
                }
            }
            if (error.isNotBlank()) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
        }
    }
}
