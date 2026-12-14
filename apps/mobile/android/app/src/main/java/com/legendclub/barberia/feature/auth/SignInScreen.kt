package com.legendclub.barberia.feature.auth

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.legendclub.barberia.data.NativeGoogleAuth
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.R
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubBrandSubtitle
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTextField
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.components.BrandMark
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.launch

private enum class AuthMode { OPTIONS, SIGN_IN, SIGN_UP, RESET }

@Composable
fun SignInScreen() {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(AuthMode.OPTIONS) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var confirmationPending by rememberSaveable { mutableStateOf(false) }
    var confirmationAddress by rememberSaveable { mutableStateOf("") }
    var emailTouched by rememberSaveable { mutableStateOf(false) }

    val normalizedEmail = email.trim().lowercase()
    val validEmail = normalizedEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))

    fun changeMode(next: AuthMode) {
        mode = next
        password = ""
        error = ""
        message = ""
        confirmationPending = false
        confirmationAddress = ""
        emailTouched = false
    }

    fun resendConfirmation() {
        val address = email.trim().lowercase()
        if (!address.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) {
            emailTouched = true
            return
        }
        busy = true
        error = ""
        message = ""
        scope.launch {
            try {
                SupabaseClientProvider.client.auth.resendEmail(OtpType.Email.SIGNUP, address)
                confirmationAddress = address
                confirmationPending = true
                message = "Te enviamos otro correo de confirmación a $address. Revisa también spam."
            } catch (reason: Exception) {
                error = friendlyAuthError(reason)
            } finally {
                busy = false
            }
        }
    }

    fun submit() {
        emailTouched = true
        if (!validEmail) {
            error = ""
            return
        }
        if (mode == AuthMode.SIGN_UP && confirmationPending && confirmationAddress == normalizedEmail) {
            resendConfirmation()
            return
        }
        if (mode == AuthMode.SIGN_IN && password.isBlank()) {
            error = "Escribe tu contraseña."
            return
        }
        if (mode == AuthMode.SIGN_UP && password.length < 8) {
            error = "La contraseña debe tener al menos 8 caracteres."
            return
        }
        val passwordValue = password
        val submittedMode = mode

        busy = true
        error = ""
        message = ""
        scope.launch {
            try {
                val auth = SupabaseClientProvider.client.auth
                when (submittedMode) {
                    AuthMode.SIGN_IN -> {
                        auth.signInWith(Email) {
                            this.email = normalizedEmail
                            this.password = passwordValue
                        }
                    }
                    AuthMode.SIGN_UP -> {
                        auth.signUpWith(Email, redirectUrl = "legendclub://auth/callback") {
                            this.email = normalizedEmail
                            this.password = passwordValue
                        }
                        if (auth.currentSessionOrNull() == null) {
                            confirmationPending = true
                            confirmationAddress = normalizedEmail
                            message = "La cuenta se creó. Confirma el correo enviado a $normalizedEmail y vuelve para iniciar sesión."
                        }
                    }
                    AuthMode.RESET -> {
                        auth.resetPasswordForEmail(
                            email = normalizedEmail,
                            redirectUrl = "legendclub://auth/reset-password",
                        )
                        message = "Te enviamos un enlace para crear una contraseña nueva. Revisa tu correo y spam."
                    }
                    AuthMode.OPTIONS -> Unit
                }
            } catch (reason: Exception) {
                error = when {
                    reason.message?.contains("email not confirmed", ignoreCase = true) == true -> {
                        confirmationPending = true
                        confirmationAddress = normalizedEmail
                        "Confirma tu correo antes de iniciar sesión."
                    }
                    else -> friendlyAuthError(reason)
                }
            } finally {
                busy = false
            }
        }
    }

    ClubBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.ime.asPaddingValues())
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(12.dp))
            BrandMark(size = 68)
            Spacer(Modifier.height(15.dp))
            Text("LEGEND CLUB", color = colors.text, fontWeight = FontWeight.Black, fontSize = 17.sp, letterSpacing = 2.5.sp)
            Text(ClubBrandSubtitle, color = colors.muted, fontWeight = FontWeight.Bold, fontSize = 9.sp, letterSpacing = 1.8.sp)
            Spacer(Modifier.height(25.dp))

            GlassCard {
                when (mode) {
                    AuthMode.OPTIONS -> {
                        PageHeading("ACCESO NATIVO", "Tu próxima cita empieza aquí.", "Entra a tu cuenta de LEGEND CLUB para reservar y gestionar tus visitas.")
                        if (error.isNotBlank()) InlineNotice(error)
                        if (message.isNotBlank()) InlineNotice(message, success = true)
                        GoogleSignInButton(
                            busy = busy,
                            onClick = {
                                val activity = context as? Activity
                                if (activity == null) {
                                    error = "No se pudo iniciar Google desde esta pantalla."
                                } else {
                                    busy = true
                                    error = ""
                                    scope.launch {
                                        try {
                                            NativeGoogleAuth.signIn(activity)
                                        } catch (_: GetCredentialCancellationException) {
                                            error = ""
                                            message = "Acceso cancelado. Puedes intentarlo cuando quieras."
                                        } catch (reason: Exception) {
                                            message = ""
                                            error = friendlyGoogleError(reason)
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }
                            },
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(Modifier.weight(1f), color = colors.glassBorder)
                            Text("O USA TU CORREO", color = colors.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            HorizontalDivider(Modifier.weight(1f), color = colors.glassBorder)
                        }
                        ClubButton("Iniciar sesión con correo", secondary = true, onClick = { changeMode(AuthMode.SIGN_IN) })
                        TextButton(onClick = { changeMode(AuthMode.SIGN_UP) }, modifier = Modifier.fillMaxWidth()) {
                            Text("¿Primera vez? Crea tu cuenta", color = colors.accent, fontWeight = FontWeight.Bold)
                        }
                    }

                    AuthMode.SIGN_IN, AuthMode.SIGN_UP, AuthMode.RESET -> {
                        val title = when (mode) {
                            AuthMode.SIGN_IN -> "Qué bueno verte."
                            AuthMode.SIGN_UP -> "Únete a Legend Club"
                            AuthMode.RESET -> "Recupera tu acceso"
                            AuthMode.OPTIONS -> "Entra a tu cuenta"
                        }
                        val description = when (mode) {
                            AuthMode.SIGN_IN -> "Inicia sesión con tu correo y contraseña."
                            AuthMode.SIGN_UP -> "Crea tu cuenta para reservar y seguir tus visitas."
                            AuthMode.RESET -> "Te enviaremos un enlace para crear una contraseña nueva."
                            AuthMode.OPTIONS -> ""
                        }
                        PageHeading(if (mode == AuthMode.RESET) "RECUPERACIÓN" else "TU CUENTA", title, description)
                        if (error.isNotBlank()) InlineNotice(error)
                        if (message.isNotBlank()) InlineNotice(message, success = true)
                        ClubTextField(
                            label = "Correo electrónico",
                            value = email,
                            onValueChange = {
                                email = it
                                emailTouched = true
                                error = ""
                                message = ""
                                if (it.trim().lowercase() != confirmationAddress) {
                                    confirmationPending = false
                                    confirmationAddress = ""
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        )
                        if (emailTouched && !validEmail) {
                            Text(
                                "Escribe un correo válido, por ejemplo nombre@dominio.com.",
                                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
                                color = colors.danger,
                                fontSize = 11.sp,
                            )
                        } else {
                            Text(
                                "Puedes usar Gmail, Outlook u otro correo; no necesitas una cuenta Google.",
                                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
                                color = colors.muted,
                                fontSize = 11.sp,
                            )
                        }
                        if (mode != AuthMode.RESET) {
                            ClubTextField(
                                label = "Contraseña",
                                value = password,
                                onValueChange = { password = it },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                isPassword = true,
                            )
                            if (mode == AuthMode.SIGN_UP) {
                                Text(
                                    "Usa al menos 8 caracteres.",
                                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
                                    color = colors.muted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        ClubButton(
                            text = when (mode) {
                                AuthMode.SIGN_IN -> "Iniciar sesión"
                                AuthMode.SIGN_UP -> if (confirmationPending) "Reenviar confirmación" else "Crear cuenta"
                                AuthMode.RESET -> "Enviar enlace de recuperación"
                                AuthMode.OPTIONS -> "Continuar"
                            },
                            loading = busy,
                            onClick = ::submit,
                        )
                        if (mode == AuthMode.SIGN_IN) {
                            TextButton(onClick = { changeMode(AuthMode.RESET) }, modifier = Modifier.fillMaxWidth()) {
                                Text("¿Olvidaste tu contraseña?", color = colors.accent)
                            }
                            if (confirmationPending && confirmationAddress == normalizedEmail) {
                                TextButton(onClick = ::resendConfirmation, modifier = Modifier.fillMaxWidth()) {
                                    Text("Reenviar correo de confirmación", color = colors.accent)
                                }
                            }
                        }
                        if (mode == AuthMode.SIGN_IN || mode == AuthMode.SIGN_UP) {
                            TextButton(
                                onClick = { changeMode(if (mode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (mode == AuthMode.SIGN_IN) "¿Primera vez? Crea tu cuenta" else "¿Ya tienes cuenta? Inicia sesión",
                                    color = colors.accent,
                                )
                            }
                        }
                        TextButton(onClick = { changeMode(AuthMode.OPTIONS) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Volver a opciones", color = colors.muted)
                        }
                    }
                }
            }
        }
    }
}

private fun friendlyAuthError(reason: Exception): String {
    val detail = reason.message.orEmpty().lowercase()
    return when {
        "invalid login credentials" in detail || "invalid credentials" in detail ->
            "El correo o la contraseña no coinciden. Revísalos e inténtalo de nuevo."
        "email not confirmed" in detail ->
            "Confirma tu correo antes de iniciar sesión."
        "already registered" in detail || "user already exists" in detail || "already been registered" in detail ->
            "Ya existe una cuenta con ese correo. Inicia sesión o recupera tu contraseña."
        "weak password" in detail || "password should be" in detail || "at least 8" in detail ->
            "La contraseña debe tener al menos 8 caracteres."
        "rate limit" in detail || "too many requests" in detail ->
            "Hubo varios intentos seguidos. Espera un momento y vuelve a intentarlo."
        "unknownhost" in detail || "timeout" in detail || "no address associated" in detail || "network" in detail ->
            "No pudimos conectar. Revisa tu conexión a internet e inténtalo de nuevo."
        else -> "No pudimos completar la solicitud. Revisa tus datos e inténtalo de nuevo."
    }
}

private fun friendlyGoogleError(reason: Exception): String {
    val detail = reason.message.orEmpty().lowercase()
    return when {
        reason is NoCredentialException -> "Google no pudo mostrar tus cuentas en este momento. Revisa sus servicios e inténtalo de nuevo."
        "developer_error" in detail || "invalid_client" in detail || "unauthorized_client" in detail || "id token" in detail ->
            "Google rechazó la configuración de esta instalación. Comprueba el SHA-1 y los clientes OAuth de Android."
        "network" in detail || "timeout" in detail || "unknownhost" in detail ->
            "No pudimos conectar con Google. Revisa tu conexión e inténtalo de nuevo."
        else -> "No pudimos iniciar con Google. Inténtalo de nuevo o accede con tu correo."
    }
}

@Composable
private fun GoogleSignInButton(busy: Boolean, onClick: () -> Unit) {
    val labelColor = Color(0xFFE3E3E3)
    Surface(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF131314),
        contentColor = labelColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8E918F)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = labelColor, strokeWidth = 2.dp)
            } else {
                Box(
                    Modifier.size(24.dp).background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.google_g),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Text("Continuar con Google", modifier = Modifier.padding(start = 10.dp), color = labelColor, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}
