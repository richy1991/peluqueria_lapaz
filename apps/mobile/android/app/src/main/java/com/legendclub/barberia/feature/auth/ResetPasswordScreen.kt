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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.legendclub.barberia.data.PushTokenRepository
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTextField
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun ResetPasswordScreen(onDone: () -> Unit) {
    val client = SupabaseClientProvider.client
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }

    fun save() {
        if (password.length < 8) {
            error = "La contraseña debe tener al menos 8 caracteres."
            return
        }
        busy = true
        error = ""
        scope.launch {
            try {
                client.auth.updateUser { this.password = password }
                message = "Tu contraseña se actualizó correctamente."
                password = ""
                PushTokenRepository.signOut(context)
            } catch (reason: Exception) {
                error = reason.message ?: "No pudimos cambiar tu contraseña. Solicita un enlace nuevo."
            } finally {
                busy = false
            }
        }
    }

    ClubBackdrop {
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.ime.asPaddingValues())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            PageHeading("RECUPERAR CUENTA", "Crea una nueva contraseña", "Usa al menos 8 caracteres para proteger tu cuenta.")
            GlassCard(modifier = Modifier.padding(top = 18.dp)) {
                if (message.isNotBlank()) InlineNotice(message, success = true)
                if (error.isNotBlank()) InlineNotice(error)
                if (message.isBlank()) {
                    ClubTextField(
                        label = "Nueva contraseña",
                        value = password,
                        onValueChange = { password = it; error = "" },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isPassword = true,
                    )
                    ClubButton("Guardar contraseña", loading = busy, onClick = ::save)
                } else {
                    ClubButton("Continuar", onClick = onDone)
                }
            }
        }
    }
}
