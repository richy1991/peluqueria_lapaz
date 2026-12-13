package com.legendclub.barberia.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.SupabaseClientProvider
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
private data class ContactProfile(
    @SerialName("full_name") val fullName: String? = null,
    val phone: String? = null,
)

@Serializable
private data class ContactProfileUpdate(
    @SerialName("full_name") val fullName: String,
    val phone: String,
    @SerialName("phone_normalized") val phoneNormalized: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Composable
fun CompleteProfileScreen(onSaved: () -> Unit) {
    val colors = LocalClubColors.current
    val client = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val user = client.auth.currentSessionOrNull()?.user
    val userId = user?.id.orEmpty()
    var fullName by rememberSaveable(userId) {
        mutableStateOf(user?.userMetadata?.get("full_name")?.toString()?.trim('"').orEmpty())
    }
    var phone by rememberSaveable(userId) { mutableStateOf("") }
    var loading by rememberSaveable { mutableStateOf(true) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var successMessage by rememberSaveable { mutableStateOf("") }
    var saved by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(userId) {
        if (userId.isBlank()) {
            error = "La sesión venció. Vuelve a iniciar sesión."
            loading = false
            return@LaunchedEffect
        }
        try {
            val profile = client.from("profiles").select(columns = Columns.list("full_name", "phone")) {
                filter { eq("id", userId) }
            }.decodeList<ContactProfile>().firstOrNull()
            if (!profile?.fullName.isNullOrBlank()) fullName = profile?.fullName.orEmpty()
            phone = profile?.phone.orEmpty()
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar tu perfil. Revisa tu conexión."
        } finally {
            loading = false
        }
    }

    fun save() {
        if (busy || saved) return
        val normalizedName = fullName.trim().replace(Regex("\\s+"), " ")
        val normalizedPhone = phone.filter(Char::isDigit)
        if (normalizedName.split(' ').filter(String::isNotBlank).size < 2) {
            error = "Escribe tu nombre y apellido."
            return
        }
        if (normalizedPhone.length !in 7..15) {
            error = "Escribe un número válido, entre 7 y 15 dígitos."
            return
        }
        if (userId.isBlank()) {
            error = "La sesión venció. Vuelve a iniciar sesión."
            return
        }
        busy = true
        error = ""
        scope.launch {
            var shouldContinue = false
            try {
                client.from("profiles").update(
                    ContactProfileUpdate(
                        fullName = normalizedName,
                        phone = phone.trim(),
                        phoneNormalized = normalizedPhone,
                        updatedAt = java.time.Instant.now().toString(),
                    ),
                ) {
                    filter { eq("id", userId) }
                }
                saved = true
                successMessage = "Tu perfil se guardó correctamente."
                shouldContinue = true
            } catch (reason: Exception) {
                error = reason.message ?: "No pudimos guardar tu perfil. Inténtalo de nuevo."
            } finally {
                busy = false
            }
            if (shouldContinue) {
                delay(2_000)
                onSaved()
            }
        }
    }

    ClubBackdrop {
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.ime.asPaddingValues())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            PageHeading(
                "UN ÚLTIMO PASO",
                "Completa tu perfil",
                "Usaremos tu nombre y teléfono para identificar tus reservas y contactarte sobre tus citas.",
            )
            GlassCard(modifier = Modifier.padding(top = 18.dp)) {
                ClubTextField(
                    "Nombre completo", fullName, { fullName = it; error = "" },
                    placeholder = "Nombre y apellido",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                ClubTextField(
                    "Número de teléfono", phone, { phone = it; error = "" },
                    placeholder = "Ej. 720 12345",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                Text("Solo lo usaremos para coordinar tus reservas.", color = colors.muted, fontSize = 11.sp)
                if (error.isNotBlank()) InlineNotice(error)
                if (successMessage.isNotBlank()) InlineNotice(successMessage, success = true, glass = true, dismissAfterMillis = 2_000, onDismiss = { successMessage = "" })
                ClubButton(
                    text = when { loading -> "Cargando perfil"; saved -> "Guardado"; else -> "Guardar y continuar" },
                    enabled = !loading && !saved,
                    loading = busy,
                    onClick = ::save,
                )
            }
            Text(
                "TUS DATOS SE GUARDAN DE FORMA SEGURA",
                modifier = Modifier.padding(top = 18.dp),
                color = colors.muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp,
            )
        }
    }
}
