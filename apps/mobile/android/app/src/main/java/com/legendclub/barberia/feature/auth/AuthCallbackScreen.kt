package com.legendclub.barberia.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.theme.LocalClubColors

@Composable
fun AuthCallbackScreen(onBack: () -> Unit) {
    val colors = LocalClubColors.current
    ClubBackdrop {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(color = colors.accent)
            Text(
                "Volviendo a LEGEND CLUB",
                modifier = Modifier.padding(top = 20.dp),
                color = colors.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                "Estamos validando tu acceso de forma segura.",
                modifier = Modifier.padding(top = 8.dp),
                color = colors.muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
            ClubButton("Volver al inicio de sesión", modifier = Modifier.padding(top = 20.dp), secondary = true, onClick = onBack)
        }
    }
}
