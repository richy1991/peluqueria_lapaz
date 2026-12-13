package com.legendclub.barberia.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class ClubColors(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentForeground: Color,
    val accentSoft: Color,
    val header: Color,
    val glassSurface: Color,
    val glassRaised: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val backdropOverlay: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
)

private val DarkClubColors = ClubColors(
    background = Color(0xFF0B0D10), surface = Color(0xFF171B21), raised = Color(0xFF20262E),
    border = Color(0xFF39434E), text = Color(0xFFF2F4F7), muted = Color(0xFFA3ADB7),
    accent = Color(0xFFD0D6DE), accentForeground = Color(0xFF15191E), accentSoft = Color(0xFF2A323B),
    header = Color(0xFF080A0D), glassSurface = Color(0xA5171B21), glassRaised = Color(0xB3242B33),
    glassBorder = Color(0x806F7A86), glassHighlight = Color(0x3AFFFFFF), backdropOverlay = Color(0x6B0B0D10), success = Color(0xFF5FC99A),
    successSoft = Color(0x3333483E), danger = Color(0xFFF08087), dangerSoft = Color(0x3C3C252B),
)

private val LightClubColors = ClubColors(
    background = Color(0xFFD3D7DC), surface = Color(0xFFE6E9ED), raised = Color(0xFFDCE1E6),
    border = Color(0xFFA9B1BA), text = Color(0xFF171A1F), muted = Color(0xFF59636F),
    accent = Color(0xFF485461), accentForeground = Color(0xFFF7F8F9), accentSoft = Color(0xFFCDD4DB),
    header = Color(0xFF15191E), glassSurface = Color(0xADECEFF2), glassRaised = Color(0xB3E1E5E9),
    glassBorder = Color(0xFF8B95A0), glassHighlight = Color.White, backdropOverlay = Color(0x47D3D7DC), success = Color(0xFF18794E),
    successSoft = Color(0xFFD7EADF), danger = Color(0xFFA63243), dangerSoft = Color(0xFFF2DDE1),
)

val LocalClubColors = staticCompositionLocalOf { DarkClubColors }

@Composable
fun LegendClubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val clubColors = if (darkTheme) DarkClubColors else LightClubColors
    val materialColors = if (darkTheme) {
        darkColorScheme(
            primary = clubColors.accent,
            onPrimary = clubColors.accentForeground,
            background = clubColors.background,
            onBackground = clubColors.text,
            surface = clubColors.surface,
            onSurface = clubColors.text,
            outline = clubColors.border,
            error = clubColors.danger,
        )
    } else {
        lightColorScheme(
            primary = clubColors.accent,
            onPrimary = clubColors.accentForeground,
            background = clubColors.background,
            onBackground = clubColors.text,
            surface = clubColors.surface,
            onSurface = clubColors.text,
            outline = clubColors.border,
            error = clubColors.danger,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalClubColors provides clubColors) {
        MaterialTheme(colorScheme = materialColors, content = content)
    }
}
